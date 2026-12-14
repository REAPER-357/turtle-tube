package com.reaper357.turtletube;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(TurtleBridgePlugin.class);
        super.onCreate(savedInstanceState);
    }
}
