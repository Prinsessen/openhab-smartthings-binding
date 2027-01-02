/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.smartthingscloud.internal.handler;

import static org.openhab.binding.smartthingscloud.SmartThingsCloudBindingConstants.*;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.library.types.StringType;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.Channel;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.Thing;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseThingHandler;
import org.openhab.core.thing.binding.ThingHandler;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.type.ChannelTypeUID;
import org.openhab.core.types.Command;
import org.openhab.core.types.RefreshType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Thing handler for any SmartThings device, also one the binding has no thing type for (issue #8).
 *
 * <p>
 * {@code state} is the answer to {@code GET /devices/{deviceId}/status} as it is, with every component and the current
 * values. Rules and JSONPATH take out what they need. {@code command} is the other way: the text is sent unchanged as
 * the body of {@code POST /devices/{deviceId}/commands}.
 *
 * @author Nanna Agesen - Initial contribution
 */
@NonNullByDefault
public class SmartThingsCloudDeviceHandler extends BaseThingHandler {

    private final Logger logger = LoggerFactory.getLogger(SmartThingsCloudDeviceHandler.class);

    private @Nullable ScheduledFuture<?> pollFuture;

    public SmartThingsCloudDeviceHandler(Thing thing) {
        super(thing);
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    public void initialize() {
        SmartThingsCloudTelevisionConfiguration config = getConfigAs(SmartThingsCloudTelevisionConfiguration.class);
        if (config.deviceId.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR, "Device ID is not configured");
            return;
        }

        ensureCommandChannel();
        updateStatus(ThingStatus.UNKNOWN, ThingStatusDetail.NONE, "Waiting for first poll");
        schedulePoll(config.pollingIntervalSeconds);
    }

    /** A thing keeps the channels it was created with, so one from 1.11.0 would never show {@code command}. */
    private void ensureCommandChannel() {
        ThingHandlerCallback callback = getCallback();
        ChannelUID uid = new ChannelUID(getThing().getUID(), CHANNEL_DEVICE_COMMAND);
        if (callback == null || getThing().getChannel(uid) != null) {
            return;
        }
        try {
            Channel channel = callback.createChannelBuilder(uid, new ChannelTypeUID(BINDING_ID, "device-command"))
                    .build();
            updateThing(editThing().withChannel(channel).build());
        } catch (RuntimeException e) {
            logger.debug("No channel builder for {}: {}", uid, e.getMessage());
        }
    }

    @Override
    public void dispose() {
        cancelPoll();
        super.dispose();
    }

    @Override
    public void bridgeStatusChanged(org.openhab.core.thing.ThingStatusInfo bridgeStatusInfo) {
        if (bridgeStatusInfo.getStatus() == ThingStatus.OFFLINE) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE);
            cancelPoll();
        } else if (bridgeStatusInfo.getStatus() == ThingStatus.ONLINE) {
            SmartThingsCloudTelevisionConfiguration config = getConfigAs(SmartThingsCloudTelevisionConfiguration.class);
            schedulePoll(config.pollingIntervalSeconds);
        }
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            poll();
            return;
        }
        if (!CHANNEL_DEVICE_COMMAND.equals(channelUID.getId())) {
            return;
        }
        String body = command.toString();
        if (!(command instanceof StringType) || !isCommandBody(body)) {
            logger.warn("Not sent, {} takes JSON like {}: {}", channelUID,
                    "{\"commands\":[{\"capability\":\"switch\",\"command\":\"on\"}]}", body);
            return;
        }
        SmartThingsCloudApiClient client = getApiClient();
        if (client == null) {
            logger.warn("Cannot send command — bridge not ready");
            return;
        }
        client.sendCommand(getConfigAs(SmartThingsCloudTelevisionConfiguration.class).deviceId, body);
    }

    /** Whether the text has the form of a SmartThings command; what the device supports is for SmartThings to say. */
    private static boolean isCommandBody(String text) {
        try {
            JsonElement root = JsonParser.parseString(text);
            if (!(root instanceof JsonObject object) || !(object.get("commands") instanceof JsonArray commands)
                    || commands.isEmpty()) {
                return false;
            }
            for (JsonElement c : commands) {
                if (!(c instanceof JsonObject o) || !o.has("capability") || !o.has("command")) {
                    return false;
                }
            }
            return true;
        } catch (JsonParseException e) {
            return false;
        }
    }

    // ── Polling ────────────────────────────────────────────────────────────────

    private void schedulePoll(int intervalSeconds) {
        cancelPoll();
        pollFuture = scheduler.scheduleWithFixedDelay(this::poll, 0, intervalSeconds, TimeUnit.SECONDS);
    }

    private void cancelPoll() {
        ScheduledFuture<?> f = pollFuture;
        if (f != null) {
            f.cancel(true);
            pollFuture = null;
        }
    }

    private void poll() {
        SmartThingsCloudApiClient client = getApiClient();
        if (client == null) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.BRIDGE_OFFLINE, "Bridge not available");
            return;
        }
        readState(client);
    }

    void readState(SmartThingsCloudApiClient client) {
        String json = client.getDeviceStatus(getConfigAs(SmartThingsCloudTelevisionConfiguration.class).deviceId);
        if (json == null) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR,
                    "No response from SmartThings API");
            return;
        }
        updateState(CHANNEL_DEVICE_STATE, new StringType(json));
        updateStatus(ThingStatus.ONLINE);
    }

    private @Nullable SmartThingsCloudApiClient getApiClient() {
        Bridge bridge = getBridge();
        if (bridge == null)
            return null;
        ThingHandler handler = bridge.getHandler();
        if (handler instanceof SmartThingsCloudAccountHandler accountHandler) {
            return accountHandler.getApiClient();
        }
        return null;
    }
}
