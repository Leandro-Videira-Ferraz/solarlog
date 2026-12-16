# SolarLog Widget (Android)

Widget de tela inicial: potência agora (kW), energia de hoje (kWh), economia em R$ e curva do dia.
Lê o branch `data` do repositório (coletado a cada 30 min pelo `coleta.yml`). Não precisa de login.
Toque no widget abre o app; ↻ atualiza.

## Instalar
1. GitHub → **Actions → Build Android widget (APK) → Run workflow**.
2. Baixe o artefato `solarlog-widget-debug`, instale o `app-debug.apk` (permita fontes desconhecidas).
3. Segure na tela inicial → **Widgets → SolarLog Widget**.

Local: `gradle -p android :app:assembleDebug` (JDK 17 + Android SDK).
