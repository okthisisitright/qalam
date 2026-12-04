# Owner access and recovery guide

**Development build only. Do not use this build for irreplaceable personal writing.** Production readiness is tracked in `RELEASE_READINESS.md`.

Install the debug APK artifact only on a test Android device. On startup the ordinary layout experiment is shown. Tap its build-version label eight times within ten seconds to access private authentication. That gesture is intentionally discreet, not a security factor; anyone reading the source can discover it.

On first use create a sanctuary with a unique password of at least 12 characters, or choose to restore an existing `.qalam` file. There is no default or master password. Remember the password and separately protect the backup passphrase. The private UI automatically returns to its decoy when the activity is backgrounded; the private home also offers a Close action.

Settings offers an encrypted portable backup of journal entries, revisions, photos, imported artwork/audio and supported settings. Choose a separate passphrase and file location. Transfer the exported file independently. On a fresh test device, use the hidden entrance, choose restoration, select the file, enter the backup passphrase, and establish a new device password. Existing-vault replacement requires explicit confirmation and the current device password; export and verify an independent safety backup first.

Use **Add photo** in an entry or the import controls in Settings to select a file. File pickers lock the sanctuary; enter your password again to copy the selected file into the vault. To enable biometric unlock, enroll a strong biometric in Android Settings, then enable it in Qalam's Privacy area using your current password. Always retain that password and an independent backup passphrase; changing the sanctuary password revokes the existing biometric enrollment.

Do not rely on debug APK upgrades across independent GitHub runners: signing keys may differ. Never uninstall an app containing real data to resolve an upgrade-signature error. Production signing and device-specific recovery tests remain release gates.
