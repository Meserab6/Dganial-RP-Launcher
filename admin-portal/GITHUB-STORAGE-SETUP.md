# Persistent staff storage through GitHub (free)

The administration server stores staff accounts and the owner's self-service password override in one AES-256-GCM encrypted JSON file:

- Repository: `Meserab6/Dganial-RP-Launcher`
- Data branch: `staff-data` (separate from `main`, so staff changes do not trigger a site deployment)
- File: `admin-portal/data/staff-store.enc.json`

The repository is public, so the file is encrypted before it is sent to GitHub. Never commit plaintext staff records, password hashes, GitHub tokens, or the encryption key.

## Layero secrets

Add these environment variables to the existing Layero application. Do not remove or edit the existing `ADMIN_USERNAME` or `ADMIN_PASSWORD` values.

- `GITHUB_TOKEN`: a fine-grained GitHub personal access token for this repository only, with **Contents: Read and write** permission. No Issues, Actions, Administration, or other permissions are needed.
- `STAFF_ENCRYPTION_KEY`: exactly 64 hexadecimal characters (32 random bytes). Keep this secret and retain a secure backup; losing it makes the encrypted staff data unrecoverable.
- `GITHUB_REPOSITORY`: `Meserab6/Dganial-RP-Launcher` (optional; this is the default).
- `GITHUB_DATA_BRANCH`: `staff-data` (optional; this is the default).

Do not paste either secret into chat, GitHub source files, commits, or screenshots. Enter them only in Layero's secret/environment-variable settings.

## Behaviour

- On startup, the server downloads and decrypts the encrypted state.
- Creating staff accounts, changing staff roles, and changing a user's password updates the encrypted file in the `staff-data` branch.
- The owner login remains controlled by the existing Layero `ADMIN_USERNAME` and `ADMIN_PASSWORD` variables. This integration does not reset or replace them.
- The existing local `STAFF_DATA_FILE` mode remains available for automated tests only.
- If the GitHub token or encryption key is missing in production, startup fails closed rather than silently reverting to temporary storage.
- The first successful write creates a Git commit on `staff-data`; it does not change `main` or deploy the site.

## Recovery warning

Back up the encryption key securely. The repository stores ciphertext only; without the key, the staff records and saved owner password override cannot be decrypted.
