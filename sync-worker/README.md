# The Lab sync relay

A 40-line Cloudflare Worker that stores one encrypted blob per sync key. Free plan, no card needed.
The apps encrypt with your passphrase before upload (AES-256-GCM, key from PBKDF2); the relay only ever sees ciphertext.

## Deploy (about five minutes, once)

1. Create a free account at https://dash.cloudflare.com and install Node.js if you don't have it.
2. In a terminal:
   ```
   npm install -g wrangler
   wrangler login                      # opens the browser
   cd sync-worker
   wrangler kv namespace create WOLF   # prints an id
   ```
3. Paste that id into `wrangler.toml` (replace `PASTE_THE_ID...`).
4. `wrangler deploy` — it prints your URL, like `https://thelab-sync.<you>.workers.dev`.
5. In The Lab → Setup → Cloud sync: enter that URL and a passphrase. Use the same two on every phone.

## How the apps use it

- **Sync now** uploads this phone's full backup, encrypted.
- **Restore from cloud** downloads and replaces this phone's data (Android and web backups are interchangeable).
- Auto-sync uploads whenever the app goes to the background, if sync is set up.
