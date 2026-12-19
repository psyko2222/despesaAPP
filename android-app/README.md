# Despesas — App Android (Capacitor)

Projeto Android separado da Web App (`frontend/`). **Não altera nada na Vercel, no backend nem na base de dados PostgreSQL.**

## Como funciona (Fase 1)
- Utiliza **Capacitor 7** para gerar um `.apk` Android que carrega diretamente `https://despesa-app.vercel.app`.
- Partilha automaticamente a mesma conta, API e base de dados online que a Web App (PC/iPhone/browser).
- Sempre que há um deploy novo na Vercel, a app Android atualiza-se automaticamente sem precisar de reinstalar o APK.
- Inclui página offline em português (`www/index.html`) caso o telemóvel esteja sem internet.

## Como gerar e instalar o APK (sem instalar Android Studio)
1. No GitHub, aceda ao separador **Actions**.
2. Na barra lateral esquerda, escolha **"Compilar APK Android (Despesas)"**.
3. Clique em **"Run workflow"** > **"Run workflow"**.
4. Aguarde cerca de 3–5 minutos pela conclusão.
5. Abra a execução concluída e descarregue o artefacto **`despesas-android-apk`** (um `.zip` que contém o ficheiro `app-debug.apk`).
6. No telemóvel Android, extraia e abra `app-debug.apk` (autorize "Instalar apps desconhecidas" se solicitado).

## Estrutura
- `package.json` — Dependências Capacitor 7 (`^7.4.0`).
- `capacitor.config.json` — Configuração da app (`pt.despesas.app`, URL online, edge-to-edge).
- `www/index.html` — Ecrã de fallback quando não há ligação à internet.
- `scripts/configure_android.py` — Aplica os ícones a partir de `frontend/public/icon-512.png`, nome, cores e segurança HTTPS no projeto Android gerado no CI.

## Próximas fases (planeadas)
- **Fase 2:** Endpoint seguro de resumo + Widget nativo em Kotlin no ecrã principal do Android.
- **Fase 3 (opcional):** Notificações nativas via FCM e desbloqueio biométrico.
