package com.autotap.app.service;

interface IUiAutomationService {
    String ping();
    String dumpNodesJson();
    boolean tap(int x, int y);
    boolean swipe(int startX, int startY, int endX, int endY, int durationMs);
    boolean pressBack();
    boolean inputText(String text, boolean clearFirst);
    String launchComponent(String packageName, String resolvedActivity);
    void releaseUi();
    void destroy();
}
