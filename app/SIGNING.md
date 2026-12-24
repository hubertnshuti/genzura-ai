# Signing Genzura

Android installs an update only when it is signed with the same key as the installed app. Genzura has one permanent key, kept by the owner.

## Set up once
1. In the repository folder, run `powershell -ExecutionPolicy Bypass -File app\create-signing-key.ps1` and choose a password.
2. On GitHub open Settings > Secrets and variables > Actions and add two repository secrets:
   - `GENZURA_KEYSTORE_BASE64`: paste (the script has already copied it)
   - `GENZURA_STORE_PASSWORD`: the password
3. Open Actions > Build APK > Run workflow.
4. Back up the key file and the password in two safe places.

Without these secrets the workflow still tests and builds the app, but publishes no release.

Never commit the key or the password. People who installed an APK signed with a test key must uninstall it once.
