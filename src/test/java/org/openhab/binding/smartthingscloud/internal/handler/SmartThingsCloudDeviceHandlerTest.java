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
import org.openhab.core.config.core.Configuration;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;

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
                .withConfiguration(new Configuration(Map.of("deviceId", "dev-1"))).build();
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
}
