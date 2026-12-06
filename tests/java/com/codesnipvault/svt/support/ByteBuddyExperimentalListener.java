package com.codesnipvault.svt.support;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/**
 * Ensures ByteBuddy experimental JDK support is enabled even when tests are
 * launched directly from an IDE without Maven Surefire's argLine.
 */
public class ByteBuddyExperimentalListener implements LauncherSessionListener {

    static {
        System.setProperty("net.bytebuddy.experimental", "true");
    }

    @Override
    public void launcherSessionOpened(LauncherSession session) {
        System.setProperty("net.bytebuddy.experimental", "true");
    }
}

