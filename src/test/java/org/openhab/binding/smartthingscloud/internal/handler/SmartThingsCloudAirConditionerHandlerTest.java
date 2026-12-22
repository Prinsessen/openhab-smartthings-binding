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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.openhab.binding.smartthingscloud.SmartThingsCloudBindingConstants.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.jupiter.api.Test;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.IncreaseDecreaseType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.PercentType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.Units;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingTypeUID;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;

import com.google.gson.JsonSyntaxException;

/**
 * Issue #8 (MB4210, 2026-12-20): the channels he reads from six Samsung WindFree units with the HTTP binding. The
 * status below is his (TP2X_RAC_20K), cut to the capabilities that matter, with the device ids left out.
 *
 * @author Nanna Agesen - Initial contribution
 */
@NonNullByDefault
public class SmartThingsCloudAirConditionerHandlerTest {

    private static final String WINDFREE = """
            {
              "relativeHumidityMeasurement": {"humidity": {"value": 28, "unit": "%"}},
              "switch": {"switch": {"value": "off"}},
              "airConditionerMode": {"airConditionerMode": {"value": "cool"}},
              "audioVolume": {"volume": {"value": 0, "unit": "%"}},
              "custom.autoCleaningMode": {
                "supportedAutoCleaningModes": {"value": ["on", "off"]},
                "operatingState": {"value": "ready"},
                "progress": {"value": 0, "unit": "%"},
                "autoCleaningMode": {"value": "on"}
              },
              "samsungce.dustFilterAlarm": {
                "alarmThreshold": {"value": 500, "unit": "Hour"},
                "supportedAlarmThresholds": {"value": [180, 300, 500, 700], "unit": "Hour"}
              },
              "custom.dustFilter": {
                "dustFilterUsageStep": {"value": 1},
                "dustFilterUsage": {"value": 0},
                "dustFilterStatus": {"value": "normal"},
                "dustFilterCapacity": {"value": 500, "unit": "Hour"}
              },
              "samsungce.softwareVersion": {
                "versions": {"value": [
                  {"id": "0", "swType": "Software", "versionNumber": "02273A260324", "description": "Version"},
                  {"id": "1", "swType": "Firmware", "versionNumber": "102569A23101600", "description": "Version"},
                  {"id": "2", "swType": "Firmware", "versionNumber": "102194A19111300,102548A10000100", "description": "Version"}
                ]}
              }
            }
            """;

    private static final ZonedDateTime POLLED = ZonedDateTime.of(2026, 12, 21, 21, 0, 0, 0, ZoneId.of("Europe/Berlin"));

    private final ThingUID uid = new ThingUID(BINDING_ID, "airConditioner", "windfree");
    private final ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
    private final SmartThingsCloudAirConditionerHandler handler;

    public SmartThingsCloudAirConditionerHandlerTest() {
        Thing thing = ThingBuilder.create(new ThingTypeUID(BINDING_ID, "airConditioner"), uid).build();
        handler = new SmartThingsCloudAirConditionerHandler(thing);
        handler.setCallback(callback);
    }

    private void verifyState(String channel, Object state) {
        verify(callback).stateUpdated(eq(new ChannelUID(uid, channel)), eq((org.openhab.core.types.State) state));
    }

    @Test
    public void hisStatusFillsTheNewChannels() {
        handler.parseAndUpdate(WINDFREE, POLLED);

        verifyState(CHANNEL_AC_HUMIDITY, new QuantityType<>(28, Units.PERCENT));
        verifyState(CHANNEL_AC_VOLUME, new PercentType(0));
        verifyState(CHANNEL_AC_AUTO_CLEAN, OnOffType.ON);
        verifyState(CHANNEL_AC_AUTO_CLEAN_PROGRESS, new QuantityType<>(0, Units.PERCENT));
        verifyState(CHANNEL_AC_AUTO_CLEAN_STATE, new StringType("ready"));
        verifyState(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new QuantityType<>(500, Units.HOUR));
        verifyState(CHANNEL_AC_FILTER_USAGE, new DecimalType(0));
        verifyState(CHANNEL_AC_FILTER_STATUS, new StringType("normal"));
        verifyState(CHANNEL_AC_SOFTWARE_VERSION, new StringType("02273A260324"));
        verifyState(CHANNEL_AC_FIRMWARE_VERSION_1, new StringType("102569A23101600"));
        verifyState(CHANNEL_AC_FIRMWARE_VERSION_2, new StringType("102194A19111300,102548A10000100"));
        verifyState(CHANNEL_AC_LAST_UPDATE, new DateTimeType(POLLED));
        // the channels that were there before still work
        verifyState(CHANNEL_AC_POWER, OnOffType.OFF);
        verifyState(CHANNEL_AC_MODE, new StringType("cool"));
    }

    @Test
    public void aBrokenStatusDoesNotMoveLastUpdate() {
        assertThrows(JsonSyntaxException.class, () -> handler.parseAndUpdate("{\"switch\": ", POLLED));
        verify(callback, never()).stateUpdated(eq(new ChannelUID(uid, CHANNEL_AC_LAST_UPDATE)), any());
    }

    @Test
    public void aUnitWithoutTheCapabilitiesLeavesTheirChannelsAlone() {
        handler.parseAndUpdate("{\"switch\": {\"switch\": {\"value\": \"on\"}}, \"audioVolume\": {\"volume\": {\"value\": null}}}",
                POLLED);

        verifyState(CHANNEL_AC_POWER, OnOffType.ON);
        verifyState(CHANNEL_AC_LAST_UPDATE, new DateTimeType(POLLED));
        for (String c : new String[] { CHANNEL_AC_HUMIDITY, CHANNEL_AC_VOLUME, CHANNEL_AC_AUTO_CLEAN,
                CHANNEL_AC_FILTER_ALARM_THRESHOLD, CHANNEL_AC_FILTER_STATUS, CHANNEL_AC_SOFTWARE_VERSION }) {
            verify(callback, never()).stateUpdated(eq(new ChannelUID(uid, c)), any());
        }
    }

    @Test
    public void theFilterIntervalFallsBackToTheDustFilterCapacity() {
        handler.parseAndUpdate("{\"custom.dustFilter\": {\"dustFilterCapacity\": {\"value\": 300, \"unit\": \"Hour\"}}}",
                POLLED);
        verifyState(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new QuantityType<>(300, Units.HOUR));
    }

    @Test
    public void volumeCommands() {
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"setVolume\",\"arguments\":[40]}]}",
                handler.commandBody(CHANNEL_AC_VOLUME, new PercentType(40)));
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"setVolume\",\"arguments\":[100]}]}",
                handler.commandBody(CHANNEL_AC_VOLUME, OnOffType.ON));
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"setVolume\",\"arguments\":[0]}]}",
                handler.commandBody(CHANNEL_AC_VOLUME, OnOffType.OFF));
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"volumeUp\"}]}",
                handler.commandBody(CHANNEL_AC_VOLUME, IncreaseDecreaseType.INCREASE));
    }

    @Test
    public void autoCleanCommands() {
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"custom.autoCleaningMode\",\"command\":\"setAutoCleaningMode\",\"arguments\":[\"off\"]}]}",
                handler.commandBody(CHANNEL_AC_AUTO_CLEAN, OnOffType.OFF));
        assertNull(handler.commandBody(CHANNEL_AC_AUTO_CLEAN, new StringType("maybe")));
    }

    @Test
    public void theFilterIntervalMustBeOneTheUnitSupports() {
        handler.parseAndUpdate(WINDFREE, POLLED);

        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"samsungce.dustFilterAlarm\",\"command\":\"setAlarmThreshold\",\"arguments\":[300]}]}",
                handler.commandBody(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new QuantityType<>(300, Units.HOUR)));
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"samsungce.dustFilterAlarm\",\"command\":\"setAlarmThreshold\",\"arguments\":[700]}]}",
                handler.commandBody(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new DecimalType(700)));
        assertNull(handler.commandBody(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new QuantityType<>(250, Units.HOUR)));
    }

    /**
     * Issue #8 (MB4210, 2026-12-21): the display light is write-only, and Samsung's option names are inverted -
     * "Light_Off" turns the display ON (community.smartthings.com/t/195928, confirmed by him on his WindFree).
     */
    @Test
    public void displayCommandsAreInverted() {
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"execute\",\"command\":\"execute\",\"arguments\":[\"mode/vs/0\",{\"x.com.samsung.da.options\":[\"Light_Off\"]}]}]}",
                handler.commandBody(CHANNEL_AC_DISPLAY, OnOffType.ON));
        assertEquals(
                "{\"commands\":[{\"component\":\"main\",\"capability\":\"execute\",\"command\":\"execute\",\"arguments\":[\"mode/vs/0\",{\"x.com.samsung.da.options\":[\"Light_On\"]}]}]}",
                handler.commandBody(CHANNEL_AC_DISPLAY, OnOffType.OFF));
        assertNull(handler.commandBody(CHANNEL_AC_DISPLAY, new StringType("dim")));
    }

    /** The display cannot be read, but it always comes on when the unit does: shown ON at that moment, only then. */
    @Test
    public void theDisplayComesOnWhenTheUnitDoes() {
        String off = "{\"switch\": {\"switch\": {\"value\": \"off\"}}}";
        String on = "{\"switch\": {\"switch\": {\"value\": \"on\"}}}";
        ChannelUID display = new ChannelUID(uid, CHANNEL_AC_DISPLAY);

        handler.parseAndUpdate(on, POLLED); // first poll: the unit was already on, the display unknown
        verify(callback, never()).stateUpdated(eq(display), any());

        handler.parseAndUpdate(off, POLLED);
        verify(callback, never()).stateUpdated(eq(display), any());

        handler.parseAndUpdate(on, POLLED); // off -> on: the display is on
        verify(callback, times(1)).stateUpdated(display, OnOffType.ON);

        handler.parseAndUpdate(on, POLLED); // still on: the operator's choice stays
        verify(callback, times(1)).stateUpdated(eq(display), any());
    }

    // ── state: the raw description (issue #8) ─────────────────────────────────

    private static final String DESCRIPTION = "{\"deviceId\":\"x\",\"label\":\"Office\",\"components\":[{\"id\":\"main\"}]}";
    private static final Instant NOW = Instant.parse("2026-12-22T17:00:00Z");

    private SmartThingsCloudApiClient describing(@Nullable String answer, boolean linked) {
        SmartThingsCloudApiClient client = mock(SmartThingsCloudApiClient.class);
        when(client.getDevice(any())).thenReturn(answer);
        when(callback.isChannelLinked(new ChannelUID(uid, CHANNEL_AC_STATE))).thenReturn(linked);
        return client;
    }

    @Test
    public void stateIsTheAnswerUnchanged() {
        handler.updateRawState(describing(DESCRIPTION, true), NOW);
        verifyState(CHANNEL_AC_STATE, new StringType(DESCRIPTION));
    }

    @Test
    public void stateCostsNoRequestWithoutAnItem() {
        SmartThingsCloudApiClient client = describing(DESCRIPTION, false);
        handler.updateRawState(client, NOW);
        verify(client, never()).getDevice(any());
    }

    @Test
    public void stateIsReadOnceAnHourNotAtEveryPoll() {
        SmartThingsCloudApiClient client = describing(DESCRIPTION, true);
        handler.updateRawState(client, NOW);
        handler.updateRawState(client, NOW.plusSeconds(6));
        handler.updateRawState(client, NOW.plusSeconds(3599));
        verify(client, times(1)).getDevice(any());
        handler.updateRawState(client, NOW.plusSeconds(3600));
        verify(client, times(2)).getDevice(any());
    }

    @Test
    public void aFailedStateReadIsTriedAgainAfterFiveMinutesAndChangesNothing() {
        SmartThingsCloudApiClient client = describing(null, true);
        handler.updateRawState(client, NOW);
        handler.updateRawState(client, NOW.plusSeconds(299));
        verify(client, times(1)).getDevice(any());
        handler.updateRawState(client, NOW.plusSeconds(300));
        verify(client, times(2)).getDevice(any());
        verify(callback, never()).stateUpdated(any(), any());
        verify(callback, never()).statusUpdated(any(), any());
    }
}
