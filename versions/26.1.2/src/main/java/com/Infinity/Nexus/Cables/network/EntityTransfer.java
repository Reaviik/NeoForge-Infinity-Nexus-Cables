package com.Infinity.Nexus.Cables.network;

import com.Infinity.Nexus.Cables.blocks.CableBlock;
import com.Infinity.Nexus.Cables.blocks.CableBlockEntity;
import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.components.FaceConfig;
import com.Infinity.Nexus.Cables.config.CableConfig;
import com.Infinity.Nexus.Cables.metrics.MetricsData;
import com.Infinity.Nexus.Cables.metrics.MetricsManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class EntityTransfer {
    private static final Identifier AIR = FaceConfig.AIR;
    private static final TagKey<EntityType<?>> BOSS_TAG = TagKey.create(
            Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("c", "bosses"));
    private static final Map<Identifier, TagKey<EntityType<?>>> ENTITY_TAGS = new HashMap<>();

    private EntityTransfer() {}

    public static void run(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork network,
            long gameTime,
            Map<BlockPos, Boolean> powered) {
        List<CableNetwork.EntityEndpoint> extracts =
                awake(extractor, gameTime, active(level, powered, network.entityExtracts()));
        List<CableNetwork.EntityEndpoint> inserts = active(level, powered, network.entityInserts());
        if (extracts.isEmpty() || inserts.isEmpty()) return;

        int limit = network.transferLimit(CableType.ENTITY);
        if (limit <= 0) return;

        MetricsData metrics = MetricsManager.get(level);
        int operations = CableConfig.operationsPerTick(extractor.getCableType(), CableType.ENTITY, extractor.getCableTier());
        int[] moved = new int[6];
        Set<UUID> movedThisCycle = new HashSet<>();

        for (int operation = 0; operation < operations; operation++) {
            for (CableNetwork.EntityEndpoint extract : extracts) {
                int initial = limit(limit, extract.channel().maxAmount());
                if (initial <= 0) continue;
                moved[extract.face().ordinal()] += transferBatch(
                        level, extractor, extract, inserts, initial, movedThisCycle, metrics);
            }
        }

        for (CableNetwork.EntityEndpoint extract : extracts) {
            extractor.recordTransferResult(extract.face(), CableType.ENTITY, gameTime, moved[extract.face().ordinal()]);
        }
    }

    private static List<CableNetwork.EntityEndpoint> awake(
            CableBlockEntity extractor,
            long gameTime,
            List<CableNetwork.EntityEndpoint> extracts) {
        List<CableNetwork.EntityEndpoint> awake = new ArrayList<>(extracts.size());
        for (CableNetwork.EntityEndpoint extract : extracts) {
            if (!extractor.isTransferSleeping(extract.face(), CableType.ENTITY, gameTime)) {
                awake.add(extract);
            }
        }
        return awake;
    }

    private static List<CableNetwork.EntityEndpoint> active(
            ServerLevel level,
            Map<BlockPos, Boolean> powered,
            List<CableNetwork.EntityEndpoint> endpoints) {
        List<CableNetwork.EntityEndpoint> active = new ArrayList<>(endpoints.size());
        for (CableNetwork.EntityEndpoint endpoint : endpoints) {
            FaceConfig.SignalMode signal = endpoint.channel().signal();
            if (signal != FaceConfig.SignalMode.IGNORED) {
                boolean hasSignal = powered.computeIfAbsent(endpoint.cablePos(), level::hasNeighborSignal);
                if (!signalActive(hasSignal, signal)) continue;
            }
            active.add(endpoint);
        }
        return active;
    }

    private static boolean signalActive(boolean powered, FaceConfig.SignalMode signal) {
        return switch (signal) {
            case IGNORED -> true;
            case HIGH -> powered;
            case LOW -> !powered;
        };
    }

    private static int transferBatch(
            ServerLevel level,
            CableBlockEntity extractor,
            CableNetwork.EntityEndpoint extract,
            List<CableNetwork.EntityEndpoint> inserts,
            int initial,
            Set<UUID> movedThisCycle,
            MetricsData metrics) {
        if (!level.isLoaded(extract.targetPos())) return 0;

        List<Entity> candidates = extractionCandidates(level, extract);
        if (candidates.isEmpty()) return 0;

        List<CableNetwork.EntityEndpoint> destinations = new ArrayList<>(inserts.size());
        for (CableNetwork.EntityEndpoint insert : inserts) {
            if (!sameTarget(extract, insert) && level.isLoaded(insert.targetPos())) {
                destinations.add(insert);
            }
        }
        if (destinations.isEmpty()) return 0;

        FaceConfig.Distribution distribution = extract.channel().dist();
        if (distribution == FaceConfig.Distribution.RANDOM) {
            Collections.shuffle(destinations);
        }

        int offset = distribution == FaceConfig.Distribution.ROUND_ROBIN
                ? extractor.nextRoundRobinIndex(extract.face(), CableType.ENTITY, destinations.size())
                : 0;
        Map<BlockPos, Integer> sentToTarget = new HashMap<>();
        Map<BlockPos, Map<EntityType<?>, Integer>> destinationCounts = new HashMap<>();
        int keepHereLimit = Math.max(0, extract.channel().keepHere());
        Map<EntityType<?>, Integer> sourceCounts = keepHereLimit > 0
                ? countTypes(candidates)
                : Map.of();
        int remaining = initial;

        for (Entity entity : candidates) {
            if (remaining <= 0) break;
            if (!canMove(entity, extract, movedThisCycle)) continue;

            EntityType<?> type = entity.getType();
            if (keepHereLimit > 0 && sourceCounts.getOrDefault(type, 0) <= keepHereLimit) continue;

            for (int index = 0; index < destinations.size() && remaining > 0; index++) {
                CableNetwork.EntityEndpoint insert =
                        destinations.get((offset + index) % destinations.size());
                int targetLimit = limit(remaining, insert.channel().maxAmount());
                int alreadySent = sentToTarget.getOrDefault(insert.targetPos(), 0);
                if (alreadySent >= targetLimit) continue;

                if (!accepts(insert, entity)) continue;

                int keepLimit = combineKeep(extract.channel().keepAmount(), insert.channel().keepAmount());
                AABB destinationCell = null;
                boolean alreadyInDestination = false;
                if (keepLimit > 0) {
                    destinationCell = blockArea(insert.targetPos());
                    AABB area = destinationCell;
                    Map<EntityType<?>, Integer> counts = destinationCounts.computeIfAbsent(
                            insert.targetPos(),
                            pos -> countTypes(level.getEntitiesOfClass(Entity.class, area)));
                    alreadyInDestination = area.intersects(entity.getBoundingBox());
                    int occupied = counts.getOrDefault(type, 0) - (alreadyInDestination ? 1 : 0);
                    if (occupied >= keepLimit) continue;
                }

                long started = System.nanoTime();
                UUID movedId = move(level, entity, insert.targetPos());
                metrics.record(CableType.ENTITY, movedId == null ? 0 : 1,
                        System.nanoTime() - started, insert.distance(),
                        level.dimension(), extractor.getBlockPos(), extract.face());
                if (movedId == null) continue;

                movedThisCycle.add(movedId);
                if (keepHereLimit > 0) {
                    sourceCounts.merge(type, -1, Integer::sum);
                }
                if (keepLimit > 0 && destinationCell != null && !alreadyInDestination) {
                    destinationCounts.get(insert.targetPos()).merge(type, 1, Integer::sum);
                }
                sentToTarget.merge(insert.targetPos(), 1, Integer::sum);
                remaining--;
                break;
            }
        }

        return initial - remaining;
    }

    private static Map<EntityType<?>, Integer> countTypes(List<? extends Entity> entities) {
        Map<EntityType<?>, Integer> counts = new HashMap<>();
        for (Entity entity : entities) {
            if (!entity.isAlive()) continue;
            counts.merge(entity.getType(), 1, Integer::sum);
        }
        return counts;
    }

    private static List<Entity> extractionCandidates(ServerLevel level, CableNetwork.EntityEndpoint extract) {
        if (CableConfig.entityExtractOnlyConnectedBlock()) {
            BlockPos target = extract.targetPos();
            return level.getEntitiesOfClass(Entity.class, blockArea(target),
                    entity -> entity.blockPosition().equals(target));
        }
        return level.getEntitiesOfClass(Entity.class,
                scanArea(extract.targetPos(), CableConfig.entityExtractScanRadius(extract.tier())));
    }

    private static AABB scanArea(BlockPos pos, int radius) {
        if (radius <= 0) {
            return blockArea(pos);
        }
        return new AABB(
                pos.getX() - radius,
                pos.getY() - radius,
                pos.getZ() - radius,
                pos.getX() + radius + 1,
                pos.getY() + radius + 1,
                pos.getZ() + radius + 1);
    }

    private static AABB blockArea(BlockPos pos) {
        return new AABB(
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                pos.getX() + 1.0D,
                pos.getY() + 1.0D,
                pos.getZ() + 1.0D);
    }

    private static boolean canMove(
            Entity entity,
            CableNetwork.EntityEndpoint extract,
            Set<UUID> movedThisCycle) {
        if (!entity.isAlive() || entity.isRemoved()) return false;
        if (entity.isSpectator() || entity.isPassenger() || entity.isVehicle()) return false;
        if (entity instanceof Player player && player.isSleeping()) return false;
        if (movedThisCycle.contains(entity.getUUID())) return false;

        FaceConfig.EntityChannel.Category category = category(entity);
        if (category == null) return false;
        if (!category.isEnabled(extract.channel().categories())) return false;

        return sizeAllowed(entity, extract.tier()) && accepts(extract, entity);
    }

    private static boolean accepts(CableNetwork.EntityEndpoint endpoint, Entity entity) {
        FaceConfig.EntityChannel channel = endpoint.channel();
        FaceConfig.EntityChannel.Category category = category(entity);
        if (category == null || !category.isEnabled(channel.categories())) return false;
        if (!sizeAllowed(entity, endpoint.tier())) return false;
        if (!matchesConfiguredFilter(entity)) return false;
        return matchesFilter(entity, channel.filter());
    }

    private static boolean matchesConfiguredFilter(Entity entity) {
        Identifier id = EntityType.getKey(entity.getType());
        if (CableConfig.entityBlocked(id)) return false;

        if (!CableConfig.entityTransferBosses() && entity.getType().builtInRegistryHolder().is(BOSS_TAG)) return false;
        if (!CableConfig.entityTransferPlayers() && entity instanceof Player) return false;
        if (!CableConfig.entityTransferNamed() && entity.hasCustomName()) return false;

        return true;
    }

    private static boolean matchesFilter(Entity entity, FaceConfig.EntityFilter filter) {
        if (entity instanceof Mob mob) {
            if (filter.mobGroup() == FaceConfig.MobGroup.PASSIVE && mob instanceof Enemy) return false;
            if (filter.mobGroup() == FaceConfig.MobGroup.HOSTILE && !(mob instanceof Enemy)) return false;
            if (filter.ageGroup() == FaceConfig.AgeGroup.BABY && !mob.isBaby()) return false;
            if (filter.ageGroup() == FaceConfig.AgeGroup.ADULT && mob.isBaby()) return false;
        }

        if (!filter.enabled()) return true;

        Identifier id = EntityType.getKey(entity.getType());
        boolean hasEntities = !filter.entities().isEmpty();
        boolean hasTag = !AIR.equals(filter.tag());
        if (!hasEntities && !hasTag) return true;

        boolean match = (hasEntities && filter.entities().contains(id))
                || (hasTag && entity.getType().builtInRegistryHolder().is(entityTag(filter.tag())));
        return filter.inverted() != match;
    }

    private static boolean sizeAllowed(Entity entity, com.Infinity.Nexus.Cables.components.CableTier tier) {
        var dimensions = entity.getDimensions(entity.getPose());
        return dimensions.width() <= CableConfig.entityMaxWidth(tier) + 1.0E-6D
                && dimensions.height() <= CableConfig.entityMaxHeight(tier) + 1.0E-6D;
    }

    private static UUID move(ServerLevel level, Entity entity, BlockPos targetPos) {
        Vec3 target = targetPosition(level, entity, targetPos);
        if (target == null) return null;

        if (entity instanceof ServerPlayer player) {
            player.teleportTo(target.x, target.y, target.z);
            return entity.getUUID();
        }

        EntityType<?> type = entity.getType();
        if (type.canSerialize() && type.canSummon()) {
            Entity copy = type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (copy != null) {
                copy.restoreFrom(entity);
                copy.setUUID(UUID.randomUUID());
                copy.snapTo(target.x, target.y, target.z, entity.getYRot(), entity.getXRot());
                copy.setDeltaMovement(Vec3.ZERO);
                if (level.addFreshEntity(copy)) {
                    entity.discard();
                    return copy.getUUID();
                }
            }
        }

        entity.teleportTo(target.x, target.y, target.z);
        return entity.getUUID();
    }

    private static Vec3 targetPosition(ServerLevel level, Entity entity, BlockPos targetPos) {
        if (!CableNetwork.canEntityOccupy(level, targetPos)) return null;

        var dimensions = entity.getDimensions(entity.getPose());
        double halfWidth = dimensions.width() / 2.0D;
        double height = dimensions.height();
        double x = targetPos.getX() + 0.5D;
        double y = targetPos.getY();
        double z = targetPos.getZ() + 0.5D;
        AABB targetBox = new AABB(x - halfWidth, y, z - halfWidth,
                x + halfWidth, y + height, z + halfWidth);
        if (!canPlaceEntityAt(level, entity, targetBox)) return null;

        return new Vec3(x, y, z);
    }

    private static boolean canPlaceEntityAt(ServerLevel level, Entity entity, AABB targetBox) {
        if (!level.noEntityCollision(entity, targetBox)) return false;
        if (!level.noBorderCollision(entity, targetBox)) return false;

        int minX = Mth.floor(targetBox.minX);
        int minY = Mth.floor(targetBox.minY);
        int minZ = Mth.floor(targetBox.minZ);
        int maxX = Mth.floor(targetBox.maxX);
        int maxY = Mth.floor(targetBox.maxY);
        int maxZ = Mth.floor(targetBox.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CableBlock) {
                boolean facaded = level.getBlockEntity(pos) instanceof CableBlockEntity cable && cable.hasFacade();
                if (!facaded) continue;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            for (AABB box : shape.move(pos.getX(), pos.getY(), pos.getZ()).toAabbs()) {
                if (targetBox.intersects(box)) return false;
            }
        }
        return true;
    }

    private static int combineKeep(int sourceKeep, int destinationKeep) {
        int source = Math.max(0, sourceKeep);
        int destination = Math.max(0, destinationKeep);
        if (source <= 0) return destination;
        if (destination <= 0) return source;
        return Math.min(source, destination);
    }

    private static FaceConfig.EntityChannel.Category category(Entity entity) {
        if (entity instanceof Player) return FaceConfig.EntityChannel.Category.PLAYER;
        if (entity instanceof ItemEntity) return FaceConfig.EntityChannel.Category.ITEM;
        if (entity instanceof ExperienceOrb) return FaceConfig.EntityChannel.Category.XP;
        if (entity instanceof Mob) return FaceConfig.EntityChannel.Category.MOB;
        return null;
    }

    private static TagKey<EntityType<?>> entityTag(Identifier id) {
        return ENTITY_TAGS.computeIfAbsent(id, key -> TagKey.create(Registries.ENTITY_TYPE, key));
    }

    private static boolean sameTarget(CableNetwork.EntityEndpoint extract, CableNetwork.EntityEndpoint insert) {
        return extract.targetPos().equals(insert.targetPos());
    }

    private static int limit(int base, int configured) {
        return configured > 0 ? Math.min(base, configured) : base;
    }
}
