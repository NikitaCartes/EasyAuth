package xyz.nikitacartes.easyauth.utils;

import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;

import java.util.HashMap;
import java.util.Locale;

import static xyz.nikitacartes.easyauth.EasyAuth.DB;
import static xyz.nikitacartes.easyauth.EasyAuth.config;
import static xyz.nikitacartes.easyauth.EasyAuth.extendedConfig;

// PlayersCache for player data
public class PlayersCache {
    private static final HashMap<String, PlayerEntryV1> playerDataCache = new HashMap<>();

    /**
     * Use the letter case rules of the database: with allow-case-insensitive-username=false,
     * one entry is for all letter cases of a nickname.
     */
    private static String key(String username) {
        return extendedConfig.allowCaseInsensitiveUsername ? username : username.toLowerCase(Locale.ENGLISH);
    }

    public static void put(String username, PlayerEntryV1 data) {
        playerDataCache.put(key(username), data);
    }

    public static PlayerEntryV1 get(String username) {
        return playerDataCache.get(key(username));
    }

    public static PlayerEntryV1 getOrLoadOrRegister(String username) {
        PlayerEntryV1 playerEntryV1 = playerDataCache.get(key(username));
        // Cache should contain the player's data, but Floodgate players are not cached for some reason
        if (playerEntryV1 == null) {
            playerEntryV1 = loadOrRegister(username);
        }
        return playerEntryV1;
    }

    public static PlayerEntryV1 loadOrRegister(String username) {
        PlayerEntryV1 playerEntryV1 = DB.getUserData(username);
        if (playerEntryV1 == null) {
            playerEntryV1 = new PlayerEntryV1(username);
            if (config.offlineByDefault) {
                playerEntryV1.onlineAccount = PlayerEntryV1.OnlineAccount.FALSE;
            }
            DB.registerUser(playerEntryV1);
        }
        playerDataCache.put(key(username), playerEntryV1);
        return playerEntryV1;
    }

    public static PlayerEntryV1 getOrCreate(String username) {
        PlayerEntryV1 data = playerDataCache.get(key(username));

        if (data == null) {
            data = new PlayerEntryV1(username);
            playerDataCache.put(key(username), data);
        }
        return data;
    }

}
