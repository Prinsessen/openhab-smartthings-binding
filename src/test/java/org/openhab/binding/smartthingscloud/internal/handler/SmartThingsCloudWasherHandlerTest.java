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

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingTypeUID;
import org.openhab.core.thing.ThingUID;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.ThingBuilder;

import com.google.gson.JsonParser;

/**
 * Issue #6 (shabetai, 2026-11-04): a status taken during the washing phase of a wash+dry. Samsung's
 * {@code samsungce.washerCycle.cycleType} said {@code dryingOnly} while the scheduled phases were wash 50, rinse 21,
 * spin 25, drying 120 minutes. The values below are his, cut to the attributes that matter.
 *
 * @author Nanna Agesen - Initial contribution
 */
@NonNullByDefault
public class SmartThingsCloudWasherHandlerTest {

    private static final String WASH_AND_DRY_DURING_WASH = """
            {
              "samsungce.washerCycle": {"cycleType": {"value": "dryingOnly"}, "washerCycle": {"value": "Table_02_Course_F1"}},
              "samsungce.washerOperatingState": {
                "washerJobPhase": {"value": "wash"},
                "washingProgress": {"value": null},
                "dryingProgress": {"value": null},
                "scheduledPhases": {"value": [{"phaseName": "wash", "timeInMin": 50}, {"phaseName": "rinse", "timeInMin": 21},
                                              {"phaseName": "spin", "timeInMin": 25}, {"phaseName": "drying", "timeInMin": 120}]}
              },
              "custom.dryerDryLevel": {"dryerDryLevel": {"value": "120"}}
            }
            """;

    @Test
    public void aWashAndDryIsAllInOneWhateverSamsungSays() {
        ThingUID uid = new ThingUID(BINDING_ID, "washer", "combo");
        Thing thing = ThingBuilder.create(new ThingTypeUID(BINDING_ID, "washer"), uid).build();
        ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
        SmartThingsCloudWasherHandler handler = new SmartThingsCloudWasherHandler(thing);
        handler.setCallback(callback);

        handler.parseAndUpdate(WASH_AND_DRY_DURING_WASH);

        verify(callback).stateUpdated(eq(new ChannelUID(uid, CHANNEL_CYCLE_TYPE)), eq(new StringType("allInOne")));
        verify(callback).stateUpdated(eq(new ChannelUID(uid, CHANNEL_SCHEDULED_PHASES)),
                eq(new StringType("wash 50m, rinse 21m, spin 25m, drying 120m")));
    }

    @Test
    public void withoutAPlanSamsungsWordStands() {
        ThingUID uid = new ThingUID(BINDING_ID, "washer", "combo");
        Thing thing = ThingBuilder.create(new ThingTypeUID(BINDING_ID, "washer"), uid).build();
        ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
        SmartThingsCloudWasherHandler handler = new SmartThingsCloudWasherHandler(thing);
        handler.setCallback(callback);

        handler.parseAndUpdate("{\"samsungce.washerCycle\": {\"cycleType\": {\"value\": \"washingOnly\"}}}");

        verify(callback).stateUpdated(eq(new ChannelUID(uid, CHANNEL_CYCLE_TYPE)), eq(new StringType("washingOnly")));
    }

    @Test
    public void thePhasesNameTheCycle() {
        assertEquals("washingOnly", SmartThingsCloudWasherHandler.cycleTypeOf(
                JsonParser.parseString("[{\"phaseName\": \"wash\"}, {\"phaseName\": \"rinse\"}, {\"phaseName\": \"spin\"}]")));
        assertEquals("dryingOnly", SmartThingsCloudWasherHandler.cycleTypeOf(
                JsonParser.parseString("[{\"jobName\": \"drying\", \"timeInMin\": 120}]")));
        assertEquals("allInOne", SmartThingsCloudWasherHandler.cycleTypeOf(
                JsonParser.parseString("[{\"phaseName\": \"washing\", \"timeInMin\": 45}, {\"phaseName\": \"drying\", \"timeInMin\": 115}]")));
        assertNull(SmartThingsCloudWasherHandler.cycleTypeOf(JsonParser.parseString("[]")));
        assertNull(SmartThingsCloudWasherHandler.cycleTypeOf(null));
    }

    /** The completion time is now + remaining minutes: polling again must not move it, a new remaining time must. */
    @Test
    public void theCompletionTimeOnlyMovesWithTheRemainingMinutes() {
        ThingUID uid = new ThingUID(BINDING_ID, "washer", "plain");
        Thing thing = ThingBuilder.create(new ThingTypeUID(BINDING_ID, "washer"), uid).build();
        ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
        SmartThingsCloudWasherHandler handler = new SmartThingsCloudWasherHandler(thing);
        handler.setCallback(callback);
        ChannelUID completionTime = new ChannelUID(uid, CHANNEL_COMPLETION_TIME);
        String status = "{\"samsungce.washerOperatingState\": {\"remainingTime\": {\"value\": %d}}}";

        handler.parseAndUpdate(String.format(status, 42));
        handler.parseAndUpdate(String.format(status, 42));
        verify(callback, times(1)).stateUpdated(eq(completionTime), any());

        handler.parseAndUpdate(String.format(status, 41));
        verify(callback, times(2)).stateUpdated(eq(completionTime), any());
    }
}
