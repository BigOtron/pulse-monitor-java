package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.LiveViewModel;

/** The bottom panel of the Network tab. */
public final class NetworkPanelController extends PanelController {

    public NetworkPanelController(ClientContext context) {
        super(context, LiveViewModel::network);
    }
}
