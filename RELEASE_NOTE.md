### Release notes:
#### Add
- Premium nickname migration: the option `offline-players-with-premium-nicknames` in `extended.conf` sets what happens when an offline player uses the nickname of a premium account:
  - `ALLOW`: the offline player keeps the nickname. A premium player with the same nickname logs in with the password of the offline account
  - `MIGRATE_ON_PREMIUM_JOIN` (default): when the premium player joins, the premium player enters the offline password with `/login` to keep the progress, or uses `/claim` to start over
  - `BLOCK_REGISTRATION`: the server kicks new offline players with premium nicknames. Registered offline players keep the nickname until the premium player joins, then the same as `MIGRATE_ON_PREMIUM_JOIN`
  - `MIGRATE_ALWAYS`: the server kicks new offline players with premium nicknames. Registered offline players must use `/migrate`, even when the premium player did not join
- `/claim` (permission `easyauth.commands.claim`, default `true`): a premium player takes the nickname from an offline account and starts over. The offline account waits for `/migrate`
- `/migrate <new nickname> <password>` (permission `easyauth.commands.migrate`, default `true`): an offline player that lost the nickname moves the account, the player data, the advancements and the statistics to a new nickname. The files move when the player disconnects. Until then, nobody can join with the new nickname. When the move fails, the old account keeps the files and the new nickname is free again. When the new nickname already has player files, EasyAuth renames them with the suffix `_replaced_<date>`
- `whitelist-migrated-nickname` in `extended.conf` (default `true`): a player keeps the whitelist access when the nickname or the UUID changes. After `/migrate`, EasyAuth adds the new nickname to the whitelist. After a premium player links an offline account with `/login`, EasyAuth adds the premium UUID. This applies only when the old nickname is in the whitelist or belongs to an operator. The old nickname stays in the whitelist. After `/claim`, the whitelist does not change

#### Changes
- `offline-players-with-premium-nicknames` replaces `prevent-offline-players-with-online-usernames` and `check-offline-players-with-online-usernames`. The config migration sets `BLOCK_REGISTRATION` for `prevent-...=true`, `MIGRATE_ON_PREMIUM_JOIN` for `check-...=true`, and `ALLOW` for other values
- A premium player does not get the data of a registered offline account with the same nickname without the password of that account
- `offline-by-default` uses `ALLOW`. With `forced-offline-uuid` or a global password that is not single-use, `/claim` is not available and the premium player logs in with the offline password. `BLOCK_REGISTRATION` and `MIGRATE_ALWAYS` then only kick new offline players. Only an offline player that lost the nickname through an earlier `/claim` uses `/migrate`. Other registered offline players keep the nickname and use `/login`
- When the Mojang API does not answer, a registered player logs in with the password of the offline account. Before, the player had to pass the Mojang session check. Other players still must pass it
- `/auth markAsOffline` keeps a premium player in the offline account with all values of `offline-players-with-premium-nicknames`. The player logs in with the password and gets no contested session
- With `allow-case-insensitive-username=false`, the server does not kick a premium player when the letter case of the nickname differs from the entry. The premium player logs in to the offline account in the letter case of the entry
- With `allow-case-insensitive-username=true`, only the nickname in the letter case of the Mojang account is a premium nickname. When the premium account is `Steve`, `steve` is a free offline nickname
- The "different case" message shows the nickname in the correct letter case
- With `allow-case-insensitive-username=false`, the player cache keeps one record for all letter cases of a nickname, the same as the database
- A premium player without own files gets a copy of the files of the offline account. These files have the forced UUID of the entry, or the offline UUID of the nickname in the letter case of the entry. Before, EasyAuth always used the offline UUID of the nickname
- When the premium player is on the server with the premium UUID, the server rejects an offline player with the same nickname. When the premium owner joins an entry marked online, the server kicks an offline player with the same nickname
- Smaller jar: EasyAuth does not ship libraries that it does not use,
- SQLite driver: native libraries only for Windows, macOS and Linux on x86_64 and aarch64.

#### Fix
- With `allow-case-insensitive-username=true`, `prevent-another-location-kick` ignored the letter case. A player online as `steve` blocked the player `Steve` from a different IP address. `/auth update`, `markAsOnline`, `setUuid`, `clearUuid` and `getUuid` for `steve` changed or showed the online player `Steve`
- A premium player did not get the advancements and the statistics of the offline account. The server loads these files before EasyAuth marks the player as premium. EasyAuth now copies the files of the offline account before the server creates the player
- `exempt-online-players` in `ip-limit` worked only when the same premium account was already on the server. Now the session limit does not block a premium player that logs in with `premium-auto-login`
- `max-concurrent-sessions-per-ip` counted the old session of a player that joins again from the same IP. When the server did not see the disconnect yet, the player could not join until the old session timed out

---

### Full Changelog:
https://github.com/NikitaCartes/EasyAuth/tree/HEAD/CHANGELOG.md
