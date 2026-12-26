# Infinity Nexus Cables — setup multi-versão (NeoForge, 26+)

Um único projeto Gradle com **uma subpasta por versão do Minecraft**, migrado da pasta
`../Neoforge-Infinity-Nexus-Cable-26.1.2` **sem alterar a origem**. Apenas versões **26+**.

Cada versão tem seu próprio `build/`, `run/`, `libs/`, `META-INF/neoforge.mods.toml`,
dependências e NeoForge — não há interferência entre elas. `gradlew`, `gradle/`,
`gradle.properties` e o `build.gradle` central existem uma única vez.

## Versões

| Pasta | Minecraft | NeoForge | Java | Versão do mod | Conteúdo |
|---|---|---|---|---|---|
| `versions/26.1.2` | 26.1.2 | 26.1.2.124 | 25 | 1.1.0-26.1.2 | código completo |
| `versions/26.2` | 26.2 | 26.2.0.93 | 25 | 2.0.0-26.2 | código completo (portado da 26.1.2) |
| `versions/26.3` | 26.3 | 26.3.0.103 | 25 | 3.0.0-26.3 | código completo (portado da 26.2) |
| `versions/26.4` | 26.4 | 26.4.0.34-beta | 25 | 4.0.0-26.4 | código completo (portado da 26.3) |
| `versions/26.4.1` | 26.4.1 | 26.4.1.5-beta | 25 | 5.0.0-26.4.1 | código completo (portado da 26.4) |

Há também um diretório `common/src/main/` reservado para código idêntico entre futuras
versões com `src/`; ele só é injetado em subprojetos que possuam `src/main/`, então versões
futuras mantidas apenas como base (sem `src/`) não compilam nenhum código do mod.

## Estrutura

```text
├─ gradlew / gradlew.bat / gradle/wrapper/
├─ settings.gradle              # lista de versões
├─ build.gradle                 # ModDevGradle, toolchains, repos, runs, processResources
├─ gradle.properties            # mod_id, mod_name, mod_license
├─ common/src/main/             # reservado para codigo compartilhado
└─ versions/<mc>/
   ├─ gradle.properties         # minecraft_version, neoforge_version, java_version, mod_version, ranges
   ├─ build.gradle              # dependências próprias (CurseMaven / libs locais)
   ├─ libs/                     # jars locais (Mekanism)
   └─ src/main/
      ├─ java/                  # código específico desta versão
      └─ resources/
         └─ META-INF/neoforge.mods.toml   # template original (placeholders expandidos)
```

`processResources` expande `META-INF/neoforge.mods.toml` com as propriedades compartilhadas
+ as de cada versão (`minecraft_version_range`, `neo_version`, `neo_version_range`,
`loader_version_range`, `mod_version`, etc.), preservando o conteúdo original do `mods.toml`.

## Comandos

```powershell
.\gradlew.bat :versions:26.1.2:runClient
.\gradlew.bat :versions:26.1.2:build
.\gradlew.bat build                 # gera os JARs de todas as versões
.\gradlew.bat jar_26.1.2            # gera apenas o JAR da 26.1.2
.\gradlew.bat runClient_26.1.2      # inicia apenas o cliente da 26.1.2
.\gradlew.bat runServer_26.1.2      # inicia apenas o servidor da 26.1.2
.\gradlew.bat runData_26.1.2        # roda apenas o data gen da 26.1.2
```

No painel Gradle do IntelliJ, as tasks por versão aparecem em
**InfinityNexusCable > Tasks > jars** (`jar_<versao>`) e
**InfinityNexusCable > Tasks > runs** (`runClient_<versao>`, `runServer_<versao>`,
`runData_<versao>`) — clique em uma para agir só naquela versão,
sem disparar as tasks agregadas de todas.

No IntelliJ: **File > Open** na pasta raiz e importe como projeto Gradle.

## Adicionar ou atualizar uma versão

- Atualize `neo_version` / `mod_version` no `versions/<mc>/gradle.properties` (ou ajuste
  `minecraft_version_range` / `neo_version_range` se necessário).
- Para portar uma base: crie `src/main/` nela, adicione `META-INF/neoforge.mods.toml` e
  declare as dependências no `build.gradle` dela.
- O JDK 25 é provisionado automaticamente; não é preciso trocar `JAVA_HOME`.
- `.gradle/`, `build/` e `run/` estão no `.gitignore`.
