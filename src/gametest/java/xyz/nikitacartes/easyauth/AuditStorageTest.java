package xyz.nikitacartes.easyauth;

//? if >= 1.21.5 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
*///?}
import net.minecraft.gametest.framework.GameTestHelper;
import xyz.nikitacartes.easyauth.config.StorageConfigV1;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.storage.database.DBApiException;
import xyz.nikitacartes.easyauth.storage.database.SQLite;

import java.io.IOException;
import java.nio.file.Files;
import java.time.ZonedDateTime;

//? if >= 1.21.5 {
public class AuditStorageTest {
    @GameTest
//?} else {
/*public class AuditStorageTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
*///?}
    public void persistsSessionStateAcrossSqliteReopens(GameTestHelper helper) throws IOException, DBApiException {
        verifySessionStateAcrossSqliteReopens();
        helper.succeed();
    }

    static void verifySessionStateAcrossSqliteReopens() throws IOException, DBApiException {
        var config = new StorageConfigV1();
        var directory = Files.createTempDirectory(EasyAuth.gameDirectory, "easyauth-storage-test-");
        var database = directory.resolve("sessions.db");
        config.sqlite.sqlitePath = EasyAuth.gameDirectory.relativize(database).toString();
        var storage = new SQLite(config);

        try {
            storage.connect();
            var active = registeredEntry("AuditSession");
            var expired = registeredEntry("AuditExpired");
            active.lastIp = "192.0.2.42";
            active.lastAuthenticatedDate = ZonedDateTime.parse("2026-01-02T03:04:05Z");
            active.sessionTimeout = 600;
            var activeToken = active.issueSessionToken(3600);
            var expiredToken = expired.issueSessionToken(-3600);
            storage.registerUser(active);
            storage.registerUser(expired);
            storage.close();

            storage = new SQLite(config);
            storage.connect();
            var loaded = storage.getUserData(active.username);
            var loadedExpired = storage.getUserData(expired.username);
            check(loaded != null && loadedExpired != null, "Both accounts must survive reopening SQLite");
            check(loaded.verifySessionToken(activeToken), "A valid token must survive reopening SQLite");
            check(!loaded.verifySessionToken(expiredToken), "A token for another account must not authenticate");
            check(expired.sessionTokenHash.equals(loadedExpired.sessionTokenHash)
                    && expired.sessionTokenExpires.equals(loadedExpired.sessionTokenExpires),
                    "The expired token's verifier and expiry must survive reopening SQLite");
            check(!loadedExpired.verifySessionToken(expiredToken), "An expired token must not authenticate after reopening SQLite");
            check(loaded.sessionTimeout == 600 && active.lastAuthenticatedDate.equals(loaded.lastAuthenticatedDate)
                    && active.lastIp.equals(loaded.lastIp), "IP session state must survive reopening SQLite");
            check(storage.countAccountsByIp(active.lastIp) == 1, "The persisted IP must remain queryable");
            loaded.revokeSessionToken();
            check(storage.updateUserData(loaded), "SQLite must save session revocation");
            storage.close();

            storage = new SQLite(config);
            storage.connect();
            var revoked = storage.getUserData(active.username);
            check(revoked != null && active.password.equals(revoked.password), "Revocation must preserve the registered account");
            check(revoked.sessionTokenHash == null && !revoked.verifySessionToken(activeToken),
                    "The revoked token must stay invalid after reopening SQLite");
        } finally {
            storage.close();
            Files.deleteIfExists(database);
            Files.delete(directory);
        }
    }

    private static PlayerEntryV1 registeredEntry(String username) {
        var entry = new PlayerEntryV1(username);
        // Token verification requires a registered account, but does not verify the password hash.
        entry.password = "test-only-registration-marker";
        return entry;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
