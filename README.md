# MyApplication

App Android (Kotlin/Gradle) com tela de verificação visual (host/IP, health, idToken) e políticas básicas de segurança (SecretScan + RelevantHistoryProp).

## Requisitos

- JDK 21
- Android SDK (Build Tools compatíveis)
- Gradle Wrapper (já incluso)

## Build local (rápido)

- Debug APK:
  - `./gradlew :app:assembleDebug`
- Com verificações (lint/test + secret scan):
  - `./gradlew check`

O APK debug será gerado em:
- `app/build/outputs/apk/debug/`

## Política: RelevantHistoryProp

- O endpoint `/health` exige o header:
  - `X-Relevant-History-Prop: <valor>`
- Regra (cliente): se a prop já foi registrada localmente, ela é aceita (TRUE).

## Container (export)

Este repositório não empacota o app como serviço HTTP. O fluxo recomendado em contêiner é **buildar o APK/AAB** em um ambiente isolado (CI).

### Opção A (recomendado): GitHub Actions

O workflow (CI) faz cache do Gradle, roda `secretScan`, `check` e gera artefatos.

### Opção B: Docker (build do APK)

Crie um Dockerfile que tenha JDK 21 + Android SDK. Exemplo de passos no container:

1. Instalar SDK/commandline-tools
2. Definir `ANDROID_HOME` e aceitar licenses
3. Rodar:
   - `./gradlew --no-daemon clean :app:assembleDebug`

## Segurança / Fail-proof

- `secretScan` falha o build se detectar padrões típicos de segredo/token no repo.
- Build release usa R8 (minify) e shrinkResources.
- Recursos `.dart` e `.sh` são excluídos do pacote Android (packaging.resources.excludes).

## Notas

- Existe código “híbrido” (Dart) no repositório, mas ele não é parte do build Android.
- Para produção, o backend deve validar token assinado e escopos; o mock é apenas para demo.

