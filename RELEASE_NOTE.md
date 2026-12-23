### Release notes:
#### Add
- `offline-players-with-premium-nicknames` in `extended.conf`: what happens when an offline player uses a premium nickname ([wiki](https://github.com/NikitaCartes/EasyAuth/wiki/Premium-nickname-migration)):
  - `ALLOW`: the offline player keeps the nickname. The premium player logs in with the offline password
  - `MIGRATE_ON_PREMIUM_JOIN` (default): the joining premium player keeps the progress with `/login` and the offline password, or starts over with `/claim`
  - `BLOCK_REGISTRATION`: the same, but the server kicks new offline players with premium nicknames
  - `MIGRATE_ALWAYS`: the server kicks new offline players with premium nicknames. Registered offline players must use `/migrate`
- `/claim` (`easyauth.commands.claim`, default `true`): a premium player takes the nickname from an offline account and starts over
- `/migrate <new nickname> <password>` (`easyauth.commands.migrate`, default `true`): an offline player that lost the nickname moves the account and player files to a new one on disconnect. EasyAuth renames existing files of the new nickname with the suffix `_replaced_<date>`
- `whitelist-migrated-nickname` in `extended.conf` (default `true`): `/migrate` and account linking keep the whitelist access of whitelisted players and operators

#### Changes
- `offline-players-with-premium-nicknames` replaces `prevent-offline-players-with-online-usernames` (`true` becomes `BLOCK_REGISTRATION`) and `check-offline-players-with-online-usernames` (`true` becomes `MIGRATE_ON_PREMIUM_JOIN`). Otherwise, the value is `ALLOW`
- A premium player needs the password to get the data of a registered offline account
- `offline-by-default` uses `ALLOW`. With `forced-offline-uuid` or a reusable global password, `/claim` is not available
- When the Mojang API does not answer, registered players log in with the offline password
- `/auth markAsOffline` keeps a premium player in the offline account with all values of `offline-players-with-premium-nicknames`
- With `allow-case-insensitive-username=false`, a premium player with a different letter case logs in to the offline account
- With `allow-case-insensitive-username=true`, only the letter case of the Mojang account is a premium nickname
- The "different case" message shows the correct letter case
- With `allow-case-insensitive-username=false`, the player cache keeps one record for all letter cases of a nickname
- A premium player without own files gets a copy of the offline files, also with a forced UUID or a different letter case
- The server does not let an offline player share the nickname of an online premium player
- Smaller jar: no unused libraries
- SQLite native libraries only for Windows, macOS and Linux on x86_64 and aarch64

#### Fix
- With `allow-case-insensitive-username=true`, `prevent-another-location-kick` and `/auth` commands mixed up `steve` and `Steve`
- A premium player did not get the advancements and the statistics of the offline account
- `exempt-online-players` in `ip-limit` did not exempt a premium player that logs in with `premium-auto-login`
- `max-concurrent-sessions-per-ip` counted the old session of a player that joins again from the same IP
- Minecraft 1.20.2 and newer: with `forced-offline-uuid`, the client of a premium player could get the premium UUID instead of the offline UUID. Spectators could not fly through blocks, and tamed animals did not sit [#294](https://github.com/NikitaCartes/EasyAuth/issues/294)
- `forced-offline-uuid` had no effect on NeoForge
- With `forced-offline-uuid`, the server ignored the UUID from `/auth setUuid`

---

### Full Changelog:
https://github.com/NikitaCartes/EasyAuth/tree/HEAD/CHANGELOG.md
