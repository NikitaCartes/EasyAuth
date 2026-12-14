package xyz.nikitacartes.easyauth.integrations;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static xyz.nikitacartes.easyauth.EasyAuth.extendedConfig;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogDebug;

public class MojangApi {
    /**
     * Cache of Mojang profile lookups for 10 minutes, keyed by the lowercase name.
     * The cache keeps found UUIDs and missing accounts (null), thus repeated joins do not send more requests.
     */
    private static final Map<String, CacheEntry> uuidCache = new ConcurrentHashMap<>();
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    private static final class CacheEntry {
        final UUID uuid; // null = name has no Mojang account (negative cache)
        final String name; // nickname in the letter case of the Mojang account
        final long expiresAt;

        CacheEntry(UUID uuid, String name, long expiresAt) {
            this.uuid = uuid;
            this.name = name;
            this.expiresAt = expiresAt;
        }
    }

    public static boolean isValidUsername(String username) throws IOException {
        LogDebug("Checking player " + username + " for premium status");
        HttpsURLConnection httpsURLConnection = (HttpsURLConnection) URI.create(extendedConfig.mojangApiSettings.url + username).toURL().openConnection();
        httpsURLConnection.setRequestMethod("GET");
        httpsURLConnection.setConnectTimeout(extendedConfig.mojangApiSettings.connectionTimeout);
        httpsURLConnection.setReadTimeout(extendedConfig.mojangApiSettings.readTimeout);

        int response = httpsURLConnection.getResponseCode();
        if (response == HttpURLConnection.HTTP_OK) {
            // Player has a Mojang account
            httpsURLConnection.disconnect();
            LogDebug("Player " + username + " has a Mojang account");

            return true;
        } else if (response == HttpURLConnection.HTTP_NO_CONTENT || response == HttpURLConnection.HTTP_NOT_FOUND) {
            // Player doesn't have a Mojang account
            httpsURLConnection.disconnect();
            LogDebug("Player " + username + " doesn't have a Mojang account");

            return false;
        }

        LogDebug("Unexpected response code " + response + " for player " + username);
        throw new IOException("Unexpected response code " + response + " for player " + username);
    }

    /**
     * UUID of the Mojang account with this nickname, or null when there is no such account.
     * With allow-case-insensitive-username=true, a nickname in a different letter case is a different nickname.
     */
    public static UUID getUuid(String username) throws IOException {
        String key = username.toLowerCase(Locale.ENGLISH);
        CacheEntry entry = uuidCache.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && entry.expiresAt > now) {
            LogDebug("Using cached Mojang UUID for player " + username + ": " + entry.uuid);
        } else {
            entry = fetch(username, now + CACHE_TTL_MILLIS);
            // Remove expired entries: the cache then keeps only the names of the last 10 minutes
            uuidCache.values().removeIf(cached -> cached.expiresAt <= now);
            uuidCache.put(key, entry);
        }
        if (extendedConfig.allowCaseInsensitiveUsername && entry.uuid != null && !entry.name.equals(username)) {
            LogDebug("Player " + username + " has a different letter case than the Mojang account " + entry.name);
            return null;
        }
        return entry.uuid;
    }

    private static CacheEntry fetch(String username, long expiresAt) throws IOException {
        HttpsURLConnection httpsURLConnection = (HttpsURLConnection) URI.create(extendedConfig.mojangApiSettings.url + username).toURL().openConnection();
        httpsURLConnection.setRequestMethod("GET");
        httpsURLConnection.setConnectTimeout(extendedConfig.mojangApiSettings.connectionTimeout);
        httpsURLConnection.setReadTimeout(extendedConfig.mojangApiSettings.readTimeout);

        int response = httpsURLConnection.getResponseCode();
        if (response == HttpURLConnection.HTTP_OK) {
            String responseBody = new String(httpsURLConnection.getInputStream().readAllBytes());
            httpsURLConnection.disconnect();

            // Extract UUID from the response body
            String uuidString = responseBody.split("\"id\" : \"")[1].split("\"")[0];
            String name = responseBody.split("\"name\" : \"")[1].split("\"")[0];
            LogDebug("Player " + username + " has UUID: " + uuidString);
            return new CacheEntry(UUID.fromString(uuidString.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5")), name, expiresAt);
        } else if (response == HttpURLConnection.HTTP_NO_CONTENT || response == HttpURLConnection.HTTP_NOT_FOUND) {
            httpsURLConnection.disconnect();
            LogDebug("Player " + username + " not found");
            return new CacheEntry(null, null, expiresAt);
        }
        LogDebug("Unexpected response code " + response + " for player " + username);
        throw new IOException("Unexpected response code " + response + " for player " + username);
    }
}
