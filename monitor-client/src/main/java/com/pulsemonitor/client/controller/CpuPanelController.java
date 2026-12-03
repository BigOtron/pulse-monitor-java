package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.LiveViewModel;

/** The bottom panel of the CPU tab. */
public final class CpuPanelController extends PanelController {

    public CpuPanelController(ClientContext context) {
        super(context, LiveViewModel::cpu);
    }
}
