package xyz.nikitacartes.easyauth.interfaces;

import xyz.nikitacartes.easyauth.utils.MigrationService;

/**
 * Keeps the {@link MigrationService.Takeover} state of a connection or a player. Null means no takeover.
 */
public interface TakeoverHolder {
    MigrationService.Takeover easyAuth$getTakeover();

    void easyAuth$setTakeover(MigrationService.Takeover takeover);
}
