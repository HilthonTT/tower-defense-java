package com.hilthongames.towerdefense.client.screens;

import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.Set;

/** The way from one screen to the next. */
public interface Navigator {
    /** Also signs out. */
    void showLogin();

    /** @param signedIn null to play without an account */
    void showMenu(Server signedIn);

    /** Back to the menu, with the same account as before. */
    void showMenu();

    /** @param run the backend's id for this game, or null when it does not count */
    void play(GameMap map, Set<TowerType> towers, String run);
}
