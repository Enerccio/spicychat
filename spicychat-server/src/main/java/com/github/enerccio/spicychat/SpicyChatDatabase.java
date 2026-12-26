package com.github.enerccio.spicychat;

import com.github.enerccio.llm.commons.DatabaseCheck;

/**
 * The database: its Flyway history ({@code classpath:migration}, the tables of the platform and the core included) and the tables every
 * database of the application has, which the start, a restore and the backup before a migration check.
 */
public final class SpicyChatDatabase {

    public static final DatabaseCheck.Schema SCHEMA = new DatabaseCheck.Schema("classpath:migration", DatabaseCheck.Schema.PLATFORM.coreTables());

    private SpicyChatDatabase() {
    }
}
