package com.example.shizuku;

import android.view.Surface;

interface IPopFrameShizukuService {
    void destroy() = 16777114;

    boolean enableSystemWindowFlags() = 1;

    int createVirtualDisplay(in Surface surface, int width, int height, int dpi) = 2;

    void resizeVirtualDisplay(int displayId, in Surface surface, int width, int height, int dpi) = 3;

    void releaseVirtualDisplay(int displayId) = 4;

    boolean launchAppOnDisplay(int displayId, String packageName, String activityName) = 5;

    boolean injectTouchEvent(int displayId, int action, float x, float y, long downTime, long eventTime) = 6;

    boolean injectKeyEvent(int displayId, int keyCode) = 7;

    String getLastError() = 8;
}
