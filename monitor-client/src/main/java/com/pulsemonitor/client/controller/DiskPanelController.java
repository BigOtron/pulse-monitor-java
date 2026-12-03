package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.LiveViewModel;

/** The bottom panel of the Disk tab. */
public final class DiskPanelController extends PanelController {

    public DiskPanelController(ClientContext context) {
        super(context, LiveViewModel::disk);
    }
}
