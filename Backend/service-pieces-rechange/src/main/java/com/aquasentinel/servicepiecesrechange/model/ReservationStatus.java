package com.aquasentinel.servicepiecesrechange.model;

/** Cycle de vie d'une reservation de piece pour une intervention de maintenance. */
public enum ReservationStatus {
    HOLD,       // reservation anticipee (event fuite), en attente de confirmation
    RESERVED,   // reservation confirmee pour intervention
    CONSUMED,   // piece sortie du stock
    RELEASED,   // liberee manuellement / annulation
    EXPIRED     // expiree automatiquement (TTL)
}
