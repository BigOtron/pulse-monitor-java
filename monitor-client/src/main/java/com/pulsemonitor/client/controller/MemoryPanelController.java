package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.LiveViewModel;

/** The bottom panel of the Memory tab. */
public final class MemoryPanelController extends PanelController {

    public MemoryPanelController(ClientContext context) {
        super(context, LiveViewModel::memory);
    }
}
