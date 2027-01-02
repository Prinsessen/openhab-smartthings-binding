/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.smartthingscloud.internal.handler;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.openhab.binding.smartthingscloud.SmartThingsCloudBindingConstants.*;

import java.util.Map;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ChannelBuilder;
import org.openhab.core.thing.binding.builder.ThingBuilder;
import org.openhab.core.thing.type.ChannelTypeUID;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;

/**
 * Issue #8 (MB4210): a thing for any device, with nothing but SmartThings' own status.
 *
 * @author Nanna Agesen - Initial contribution
 */
@NonNullByDefault
public class SmartThingsCloudDeviceHandlerTest {

    private static final String STATUS = "{\"components\":{\"main\":{\"switch\":{\"switch\":{\"value\":\"on\"}}},"
            + "\"cooler\":{\"contactSensor\":{\"contact\":{\"value\":\"closed\"}}}}}";

    private final ThingUID uid = new ThingUID(BINDING_ID, "device", "any");
    private final ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
    private final SmartThingsCloudApiClient client = mock(SmartThingsCloudApiClient.class);
    private final SmartThingsCloudDeviceHandler handler;

    public SmartThingsCloudDeviceHandlerTest() {
        Thing thing = ThingBuilder.create(THING_TYPE_DEVICE, uid)
                .withConfiguration(new Configuration(Map.of("deviceId", "dev-1")))
                .withChannel(ChannelBuilder.create(new ChannelUID(uid, CHANNEL_DEVICE_STATE)).build()).build();
        handler = new SmartThingsCloudDeviceHandler(thing);
        handler.setCallback(callback);
    }

    @Test
    public void theTypeIsSupported() {
        assertTrue(SUPPORTED_THING_TYPES.contains(THING_TYPE_DEVICE));
    }

    @Test
    public void stateIsTheWholeAnswerUnchangedAndTheThingOnline() {
        when(client.getDeviceStatus("dev-1")).thenReturn(STATUS);
        handler.readState(client);
        verify(callback).stateUpdated(eq(new ChannelUID(uid, CHANNEL_DEVICE_STATE)), eq(new StringType(STATUS)));
        verify(callback).statusUpdated(any(), argThat(s -> s.getStatus() == ThingStatus.ONLINE));
    }

    @Test
    public void noAnswerIsOfflineAndKeepsTheLastState() {
        when(client.getDeviceStatus("dev-1")).thenReturn(null);
        handler.readState(client);
        verify(callback, never()).stateUpdated(any(), any());
        verify(callback).statusUpdated(any(), argThat(s -> s.getStatus() == ThingStatus.OFFLINE));
    }

    // ── The channel "command" ─────────────────────────────────────────────────

    private static final String SWITCH_ON = "{\"commands\":[{\"component\":\"main\",\"capability\":\"switch\",\"command\":\"on\"}]}";

    private void command(String channel, Command command) {
        Bridge bridge = mock(Bridge.class);
        SmartThingsCloudAccountHandler account = mock(SmartThingsCloudAccountHandler.class);
        when(account.getApiClient()).thenReturn(client);
        when(bridge.getHandler()).thenReturn(account);
        when(callback.getBridge(any())).thenReturn(bridge);
        handler.getThing().setBridgeUID(new ThingUID(BINDING_ID, "account", "acc"));
        handler.handleCommand(new ChannelUID(uid, channel), command);
    }

    @Test
    public void aCommandIsSentToTheDeviceUnchanged() {
        command("command", new StringType(SWITCH_ON));
        verify(client).sendCommand("dev-1", SWITCH_ON);
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "on", "{\"commands\":", "[]", "{}", "{\"commands\":[]}", "{\"commands\":\"on\"}",
            "{\"commands\":[\"on\"]}", "{\"commands\":[{\"capability\":\"switch\"}]}",
            "{\"commands\":[{\"command\":\"on\"}]}" })
    public void textThatIsNoSmartThingsCommandIsNotSent(String text) {
        command("command", new StringType(text));
        verify(client, never()).sendCommand(any(), any());
    }

    @Test
    public void onlyTextOnTheCommandChannelIsSent() {
        command("command", OnOffType.ON);
        command(CHANNEL_DEVICE_STATE, new StringType(SWITCH_ON));
        verify(client, never()).sendCommand(any(), any());
    }

    @Test
    public void refreshReadsAndSendsNothing() {
        when(client.getDeviceStatus("dev-1")).thenReturn(STATUS);
        command("command", RefreshType.REFRESH);
        verify(client).getDeviceStatus("dev-1");
        verify(client, never()).sendCommand(any(), any());
    }

    @Test
    public void aThingFromBeforeTheCommandChannelGetsIt() {
        when(callback.createChannelBuilder(any(), any())).thenAnswer(
                i -> ChannelBuilder.create((ChannelUID) i.getArgument(0)).withType((ChannelTypeUID) i.getArgument(1)));
        handler.initialize();
        handler.dispose();
        verify(callback).thingUpdated(argThat(t -> t.getChannel("command") != null && t.getChannel("state") != null));
    }
}
