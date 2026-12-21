package com.deskbridge.backend.model;

public enum CommandType {
    LOCK,
    SHUTDOWN,
    RESTART,
    SLEEP,
    HIBERNATE,
    WAKE_ON_LAN,
    /** Turn laptop keyboard backlight on (HP Victus/OMEN BIOS or hotkey fallback). */
    KEYBOARD_BACKLIGHT_ON
}
