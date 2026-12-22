/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.smartthingscloud.internal.handler;

import static org.openhab.binding.smartthingscloud.SmartThingsCloudBindingConstants.*;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.library.types.DateTimeType;
import org.openhab.core.library.types.DecimalType;
import org.openhab.core.library.types.IncreaseDecreaseType;
import org.openhab.core.library.types.OnOffType;
import org.openhab.core.library.types.PercentType;
import org.openhab.core.library.types.QuantityType;
import org.openhab.core.library.types.StringType;
import org.openhab.core.library.unit.SIUnits;
import org.openhab.core.library.unit.Units;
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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Thing handler for a Samsung SmartThings-connected air conditioner.
 *
 * <p>
 * Polls the SmartThings REST API at a configurable interval and maps capability
 * attributes to openHAB channels. Supports commands for power, mode, target
 * temperature and fan mode.
 *
 * <p>
 * Capability → channel mapping (standard SmartThings capabilities — Samsung ACs
 * do not use the samsungce namespace quirk that washers/TVs do):
 * <ul>
 * <li>{@code switch.switch} → {@code power} (read/write — switch.on / switch.off)</li>
 * <li>{@code airConditionerMode.airConditionerMode} → {@code mode} (read/write —
 * airConditionerMode.setAirConditionerMode)</li>
 * <li>{@code thermostatCoolingSetpoint.coolingSetpoint} → {@code targetTemperature}
 * (read/write — thermostatCoolingSetpoint.setCoolingSetpoint)</li>
 * <li>{@code temperatureMeasurement.temperature} → {@code currentTemperature} (read only)</li>
 * <li>{@code airConditionerFanMode.fanMode} → {@code fanMode} (read/write —
 * airConditionerFanMode.setFanMode)</li>
 * <li>{@code fanOscillationMode.fanOscillationMode} → {@code fanOscillationMode}
 * (read/write — fanOscillationMode.setFanOscillationMode)</li>
 * <li>{@code custom.airConditionerOptionalMode.acOptionalMode} → {@code optionalMode}
 * (read/write — custom.airConditionerOptionalMode.setAcOptionalMode)</li>
 * </ul>
 *
 * @author openHAB Samsung Cloud Binding - Initial contribution
 */
@NonNullByDefault
public class SmartThingsCloudAirConditionerHandler extends BaseThingHandler {

    // Power
    private static final String CMD_ON = "{\"commands\":[{\"component\":\"main\",\"capability\":\"switch\",\"command\":\"on\"}]}";
    private static final String CMD_OFF = "{\"commands\":[{\"component\":\"main\",\"capability\":\"switch\",\"command\":\"off\"}]}";

    // Mode (auto, cool, dry, fan, heat — exact supported list depends on device)
    private static final String CMD_MODE_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"airConditionerMode\",\"command\":\"setAirConditionerMode\",\"arguments\":[\"%s\"]}]}";

    // Target temperature — SmartThings expects a numeric argument (not a string)
    private static final String CMD_SETPOINT_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"thermostatCoolingSetpoint\",\"command\":\"setCoolingSetpoint\",\"arguments\":[%s]}]}";

    // Fan mode (auto, low, medium, high, turbo — exact supported list depends on device)
    private static final String CMD_FAN_MODE_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"airConditionerFanMode\",\"command\":\"setFanMode\",\"arguments\":[\"%s\"]}]}";

    // Fan oscillation mode (fixed, vertical, horizontal, all, etc. — device-dependent)
    private static final String CMD_FAN_OSCILLATION_MODE_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"fanOscillationMode\",\"command\":\"setFanOscillationMode\",\"arguments\":[\"%s\"]}]}";

    // Optional mode (windFree, sleep, speed, etc. — Samsung-specific, device-dependent)
    private static final String CMD_OPTIONAL_MODE_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"custom.airConditionerOptionalMode\",\"command\":\"setAcOptionalMode\",\"arguments\":[\"%s\"]}]}";

    // Beep volume, 0-100 (audioVolume); volumeUp / volumeDown for INCREASE / DECREASE
    private static final String CMD_VOLUME_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"setVolume\",\"arguments\":[%d]}]}";
    private static final String CMD_VOLUME_STEP_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"audioVolume\",\"command\":\"%s\"}]}";

    // Auto clean on/off (custom.autoCleaningMode; supportedAutoCleaningModes is ["on","off"])
    private static final String CMD_AUTO_CLEAN_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"custom.autoCleaningMode\",\"command\":\"setAutoCleaningMode\",\"arguments\":[\"%s\"]}]}";

    // Filter alarm interval in hours (samsungce.dustFilterAlarm; one of supportedAlarmThresholds)
    private static final String CMD_FILTER_ALARM_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"samsungce.dustFilterAlarm\",\"command\":\"setAlarmThreshold\",\"arguments\":[%d]}]}";

    // Display light (execute mode/vs/0). Samsung's option names are inverted: Light_Off turns the display ON
    private static final String CMD_DISPLAY_FMT = "{\"commands\":[{\"component\":\"main\",\"capability\":\"execute\",\"command\":\"execute\",\"arguments\":[\"mode/vs/0\",{\"x.com.samsung.da.options\":[\"%s\"]}]}]}";

    /** The description hardly ever changes, and SmartThings counts every read: once an hour, after a failure 5 min. */
    static final Duration STATE_INTERVAL = Duration.ofHours(1);
    static final Duration STATE_RETRY = Duration.ofMinutes(5);

    /** Channels added since 1.10.0, with their types: added on start to a thing created by an older version. */
    private static final String[][] CHANNELS = { { CHANNEL_AC_HUMIDITY, "ac-humidity" },
            { CHANNEL_AC_VOLUME, "ac-volume" }, { CHANNEL_AC_AUTO_CLEAN, "ac-auto-clean" },
            { CHANNEL_AC_AUTO_CLEAN_PROGRESS, "ac-auto-clean-progress" },
            { CHANNEL_AC_AUTO_CLEAN_STATE, "ac-auto-clean-state" },
            { CHANNEL_AC_FILTER_ALARM_THRESHOLD, "ac-filter-alarm-threshold" },
            { CHANNEL_AC_FILTER_USAGE, "ac-filter-usage" }, { CHANNEL_AC_FILTER_STATUS, "ac-filter-status" },
            { CHANNEL_AC_SOFTWARE_VERSION, "ac-software-version" },
            { CHANNEL_AC_FIRMWARE_VERSION_1, "ac-firmware-version-1" },
            { CHANNEL_AC_FIRMWARE_VERSION_2, "ac-firmware-version-2" }, { CHANNEL_AC_LAST_UPDATE, "ac-last-update" },
            { CHANNEL_AC_DISPLAY, "ac-display" }, { CHANNEL_AC_STATE, "ac-state" } };

    private final Logger logger = LoggerFactory.getLogger(SmartThingsCloudAirConditionerHandler.class);
    private final Gson gson = new GsonBuilder().create();

    private @Nullable ScheduledFuture<?> pollFuture;

    /** The filter alarm intervals the unit accepts, from its last status; empty until the first poll. */
    private volatile List<Integer> supportedFilterAlarmHours = List.of();

    /** Power as of the last poll; null until the first. The display is set ON only on an off -> on change. */
    private volatile @Nullable Boolean lastPowerOn;

    /** When the raw description (channel state) is read next; null = now. */
    private volatile @Nullable Instant nextStateRead;

    public SmartThingsCloudAirConditionerHandler(Thing thing) {
        super(thing);
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    public void initialize() {
        SmartThingsCloudAirConditionerConfiguration config = getConfigAs(
                SmartThingsCloudAirConditionerConfiguration.class);
        if (config.deviceId.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR, "Device ID is not configured");
            return;
        }

        ensureAllChannels();
        updateStatus(ThingStatus.UNKNOWN, ThingStatusDetail.NONE, "Waiting for first poll");
        schedulePoll(config.pollingIntervalSeconds);
    }

    /**
     * A thing keeps the channels it was created with, so one created before 1.10.0 would never show the new ones.
     * Adds every channel the thing type has and the thing lacks.
     */
    void ensureAllChannels() {
        ThingHandlerCallback callback = getCallback();
        if (callback == null) {
            return;
        }
        List<Channel> channels = new ArrayList<>(getThing().getChannels());
        List<String> added = new ArrayList<>();
        for (String[] c : CHANNELS) {
            ChannelUID uid = new ChannelUID(getThing().getUID(), c[0]);
            if (getThing().getChannel(uid) != null) {
                continue;
            }
            try {
                channels.add(callback.createChannelBuilder(uid, new ChannelTypeUID(BINDING_ID, c[1])).build());
                added.add(c[0]);
            } catch (RuntimeException e) {
                logger.debug("No channel builder for {}: {}", c[0], e.getMessage());
            }
        }
        if (!added.isEmpty()) {
            updateThing(editThing().withChannels(channels).build());
            logger.info("Added {} channel(s) the thing did not have: {}", added.size(), String.join(", ", added));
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
            SmartThingsCloudAirConditionerConfiguration config = getConfigAs(
                    SmartThingsCloudAirConditionerConfiguration.class);
            schedulePoll(config.pollingIntervalSeconds);
        }
    }

    // ── Commands ──────────────────────────────────────────────────────────────

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        if (command instanceof RefreshType) {
            if (CHANNEL_AC_STATE.equals(channelUID.getIdWithoutGroup())) {
                SmartThingsCloudApiClient refreshClient = getApiClient();
                if (refreshClient != null) {
                    nextStateRead = null;
                    updateRawState(refreshClient, Instant.now());
                }
                return;
            }
            poll();
            return;
        }

        SmartThingsCloudApiClient client = getApiClient();
        if (client == null) {
            logger.warn("Cannot send command — bridge not ready");
            return;
        }

        String deviceId = getConfigAs(SmartThingsCloudAirConditionerConfiguration.class).deviceId;
        String channelId = channelUID.getIdWithoutGroup();

        if (CHANNEL_AC_POWER.equals(channelId)) {
            client.sendCommand(deviceId, OnOffType.ON.equals(command) ? CMD_ON : CMD_OFF);

        } else if (CHANNEL_AC_MODE.equals(channelId)) {
            client.sendCommand(deviceId, String.format(CMD_MODE_FMT, command.toString()));

        } else if (CHANNEL_AC_TARGET_TEMPERATURE.equals(channelId)) {
            double celsius = toCelsius(command);
            // SmartThings expects a bare number, e.g. 23 or 23.5 — never quoted
            String numericArg = (celsius == Math.floor(celsius)) ? String.valueOf((int) celsius)
                    : String.valueOf(celsius);
            client.sendCommand(deviceId, String.format(CMD_SETPOINT_FMT, numericArg));

        } else if (CHANNEL_AC_FAN_MODE.equals(channelId)) {
            client.sendCommand(deviceId, String.format(CMD_FAN_MODE_FMT, command.toString()));

        } else if (CHANNEL_AC_FAN_OSCILLATION_MODE.equals(channelId)) {
            client.sendCommand(deviceId, String.format(CMD_FAN_OSCILLATION_MODE_FMT, command.toString()));

        } else if (CHANNEL_AC_OPTIONAL_MODE.equals(channelId)) {
            client.sendCommand(deviceId, String.format(CMD_OPTIONAL_MODE_FMT, command.toString()));

        } else if (CHANNEL_AC_VOLUME.equals(channelId) || CHANNEL_AC_AUTO_CLEAN.equals(channelId)
                || CHANNEL_AC_FILTER_ALARM_THRESHOLD.equals(channelId) || CHANNEL_AC_DISPLAY.equals(channelId)) {
            String body = commandBody(channelId, command);
            if (body != null) {
                client.sendCommand(deviceId, body);
            }

        } else {
            logger.debug("No command handler for channel {}", channelId);
        }
    }

    /**
     * The SmartThings command for the volume, auto clean, display and filter alarm channels, or null when the command
     * cannot be sent (wrong type, or an interval the unit does not support).
     */
    @Nullable
    String commandBody(String channelId, Command command) {
        if (CHANNEL_AC_VOLUME.equals(channelId)) {
            if (command instanceof IncreaseDecreaseType) {
                return String.format(CMD_VOLUME_STEP_FMT,
                        IncreaseDecreaseType.INCREASE.equals(command) ? "volumeUp" : "volumeDown");
            }
            if (command instanceof OnOffType) {
                return String.format(CMD_VOLUME_FMT, OnOffType.ON.equals(command) ? 100 : 0);
            }
            if (command instanceof DecimalType d) { // PercentType is a DecimalType
                return String.format(CMD_VOLUME_FMT, Math.max(0, Math.min(100, d.intValue())));
            }
        } else if (CHANNEL_AC_AUTO_CLEAN.equals(channelId)) {
            if (command instanceof OnOffType) {
                return String.format(CMD_AUTO_CLEAN_FMT, OnOffType.ON.equals(command) ? "on" : "off");
            }
        } else if (CHANNEL_AC_DISPLAY.equals(channelId)) {
            if (command instanceof OnOffType) {
                return String.format(CMD_DISPLAY_FMT, OnOffType.ON.equals(command) ? "Light_Off" : "Light_On");
            }
        } else if (CHANNEL_AC_FILTER_ALARM_THRESHOLD.equals(channelId)) {
            Integer hours = null;
            if (command instanceof QuantityType<?> qt) {
                QuantityType<?> h = qt.toUnit(Units.HOUR);
                hours = h != null ? h.intValue() : null;
            } else if (command instanceof DecimalType d) {
                hours = d.intValue();
            }
            if (hours == null) {
                logger.warn("Filter alarm interval: cannot read '{}' as hours", command);
                return null;
            }
            List<Integer> supported = supportedFilterAlarmHours;
            if (!supported.isEmpty() && !supported.contains(hours)) {
                logger.warn("Filter alarm interval {} h is not one the unit supports {} - not sent", hours, supported);
                return null;
            }
            return String.format(CMD_FILTER_ALARM_FMT, hours);
        }
        logger.debug("Channel {} does not take command {}", channelId, command);
        return null;
    }

    /** Accepts QuantityType (Number:Temperature) or plain DecimalType/String commands. */
    private double toCelsius(Command command) {
        if (command instanceof QuantityType<?> qt) {
            QuantityType<?> celsiusQt = qt.toUnit(SIUnits.CELSIUS);
            if (celsiusQt != null) {
                return celsiusQt.doubleValue();
            }
        }
        if (command instanceof DecimalType dt) {
            return dt.doubleValue();
        }
        try {
            return Double.parseDouble(command.toString());
        } catch (NumberFormatException e) {
            logger.warn("Could not parse target temperature command '{}' — defaulting to 0", command);
            return 0;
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

        String deviceId = getConfigAs(SmartThingsCloudAirConditionerConfiguration.class).deviceId;
        String json = client.getDeviceComponentStatus(deviceId);

        if (json == null) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR,
                    "No response from SmartThings API");
            return;
        }

        try {
            parseAndUpdate(json, ZonedDateTime.now());
            updateStatus(ThingStatus.ONLINE);
            updateRawState(client, Instant.now());
        } catch (Exception e) {
            logger.warn("Failed to parse SmartThings status for device {}: {}", deviceId, e.getMessage(), e);
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR, "Parse error: " + e.getMessage());
        }
    }

    /**
     * Channel state: SmartThings' answer to GET /devices/{deviceId}, as it is. Read only while an item is linked to
     * the channel, and at most once per STATE_INTERVAL. A failed read leaves the thing's status alone.
     */
    void updateRawState(SmartThingsCloudApiClient client, Instant now) {
        Instant next = nextStateRead;
        if ((next != null && now.isBefore(next)) || !isLinked(CHANNEL_AC_STATE)) {
            return;
        }
        String json = client.getDevice(getConfigAs(SmartThingsCloudAirConditionerConfiguration.class).deviceId);
        nextStateRead = now.plus(json != null ? STATE_INTERVAL : STATE_RETRY);
        if (json != null) {
            updateState(CHANNEL_AC_STATE, new StringType(json));
        }
    }

    // ── JSON parsing ──────────────────────────────────────────────────────────

    /**
     * Parses the /components/main/status response and updates channels.
     *
     * <p>
     * Top level is a map of capabilityId → { attributeName → {value, timestamp} }.
     */
    void parseAndUpdate(String json, ZonedDateTime polledAt) {
        JsonObject root = gson.fromJson(json, JsonObject.class);
        if (root == null) {
            logger.warn("Null root in SmartThings status response");
            return;
        }

        // ── power — switch.switch ─────────────────────────────────────────────
        JsonObject sw = getCapability(root, "switch");
        if (sw != null) {
            String swVal = strVal(sw, "switch");
            if (swVal != null) {
                boolean on = "on".equalsIgnoreCase(swVal);
                updateState(CHANNEL_AC_POWER, OnOffType.from(on));
                // the display cannot be read, but it always comes on with the unit
                if (on && Boolean.FALSE.equals(lastPowerOn)) {
                    updateState(CHANNEL_AC_DISPLAY, OnOffType.ON);
                }
                lastPowerOn = on;
            }
        }

        // ── mode — airConditionerMode.airConditionerMode ─────────────────────
        JsonObject acMode = getCapability(root, "airConditionerMode");
        if (acMode != null) {
            String modeVal = strVal(acMode, "airConditionerMode");
            if (modeVal != null) {
                updateState(CHANNEL_AC_MODE, new StringType(modeVal));
            }
        }

        // ── target temperature — thermostatCoolingSetpoint.coolingSetpoint ───
        JsonObject setpoint = getCapability(root, "thermostatCoolingSetpoint");
        if (setpoint != null) {
            JsonElement setpointVal = attrValue(setpoint, "coolingSetpoint");
            if (setpointVal != null && !setpointVal.isJsonNull()) {
                try {
                    updateState(CHANNEL_AC_TARGET_TEMPERATURE,
                            new QuantityType<>(setpointVal.getAsDouble(), SIUnits.CELSIUS));
                } catch (NumberFormatException e) {
                    logger.debug("Unexpected coolingSetpoint value: {}", setpointVal);
                }
            }
        }

        // ── current temperature — temperatureMeasurement.temperature ─────────
        JsonObject tempMeas = getCapability(root, "temperatureMeasurement");
        if (tempMeas != null) {
            JsonElement tempVal = attrValue(tempMeas, "temperature");
            if (tempVal != null && !tempVal.isJsonNull()) {
                try {
                    updateState(CHANNEL_AC_CURRENT_TEMPERATURE,
                            new QuantityType<>(tempVal.getAsDouble(), SIUnits.CELSIUS));
                } catch (NumberFormatException e) {
                    logger.debug("Unexpected temperature value: {}", tempVal);
                }
            }
        }

        // ── fan mode — airConditionerFanMode.fanMode ──────────────────────────
        JsonObject fanMode = getCapability(root, "airConditionerFanMode");
        if (fanMode != null) {
            String fanVal = strVal(fanMode, "fanMode");
            if (fanVal != null) {
                updateState(CHANNEL_AC_FAN_MODE, new StringType(fanVal));
            }
        }

        // ── fan oscillation mode — fanOscillationMode.fanOscillationMode ─────
        JsonObject fanOscMode = getCapability(root, "fanOscillationMode");
        if (fanOscMode != null) {
            String fanOscVal = strVal(fanOscMode, "fanOscillationMode");
            if (fanOscVal != null) {
                updateState(CHANNEL_AC_FAN_OSCILLATION_MODE, new StringType(fanOscVal));
            }
        }

        // ── optional mode — custom.airConditionerOptionalMode.acOptionalMode ─
        JsonObject optMode = getCapability(root, "custom.airConditionerOptionalMode");
        if (optMode != null) {
            String optVal = strVal(optMode, "acOptionalMode");
            if (optVal != null) {
                updateState(CHANNEL_AC_OPTIONAL_MODE, new StringType(optVal));
            }
        }

        // ── humidity — relativeHumidityMeasurement.humidity ──────────────────
        Double humidity = numVal(getCapability(root, "relativeHumidityMeasurement"), "humidity");
        if (humidity != null) {
            updateState(CHANNEL_AC_HUMIDITY, new QuantityType<>(humidity, Units.PERCENT));
        }

        // ── beep volume — audioVolume.volume ─────────────────────────────────
        Double volume = numVal(getCapability(root, "audioVolume"), "volume");
        if (volume != null) {
            updateState(CHANNEL_AC_VOLUME, new PercentType((int) Math.max(0, Math.min(100, Math.round(volume)))));
        }

        // ── auto clean — custom.autoCleaningMode ─────────────────────────────
        JsonObject autoClean = getCapability(root, "custom.autoCleaningMode");
        if (autoClean != null) {
            String mode = strVal(autoClean, "autoCleaningMode");
            if (mode != null) {
                updateState(CHANNEL_AC_AUTO_CLEAN, OnOffType.from("on".equalsIgnoreCase(mode)));
            }
            Double progress = numVal(autoClean, "progress");
            if (progress != null) {
                updateState(CHANNEL_AC_AUTO_CLEAN_PROGRESS, new QuantityType<>(progress, Units.PERCENT));
            }
            String state = strVal(autoClean, "operatingState");
            if (state != null) {
                updateState(CHANNEL_AC_AUTO_CLEAN_STATE, new StringType(state));
            }
        }

        // ── filter — samsungce.dustFilterAlarm (the interval) + custom.dustFilter ─
        JsonObject filterAlarm = getCapability(root, "samsungce.dustFilterAlarm");
        JsonObject dustFilter = getCapability(root, "custom.dustFilter");
        Double threshold = numVal(filterAlarm, "alarmThreshold");
        if (threshold == null) {
            threshold = numVal(dustFilter, "dustFilterCapacity");
        }
        if (threshold != null) {
            updateState(CHANNEL_AC_FILTER_ALARM_THRESHOLD, new QuantityType<>(threshold, Units.HOUR));
        }
        JsonElement supported = filterAlarm == null ? null : attrValue(filterAlarm, "supportedAlarmThresholds");
        if (supported != null && supported.isJsonArray()) {
            List<Integer> hours = new ArrayList<>();
            for (JsonElement e : supported.getAsJsonArray()) {
                if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
                    hours.add(e.getAsInt());
                }
            }
            supportedFilterAlarmHours = List.copyOf(hours);
        }
        Double usage = numVal(dustFilter, "dustFilterUsage");
        if (usage != null) {
            updateState(CHANNEL_AC_FILTER_USAGE, new DecimalType(usage));
        }
        String filterStatus = dustFilter == null ? null : strVal(dustFilter, "dustFilterStatus");
        if (filterStatus != null) {
            updateState(CHANNEL_AC_FILTER_STATUS, new StringType(filterStatus));
        }

        // ── versions — samsungce.softwareVersion.versions[0..2].versionNumber ─
        JsonObject swVersion = getCapability(root, "samsungce.softwareVersion");
        JsonElement versions = swVersion == null ? null : attrValue(swVersion, "versions");
        if (versions != null && versions.isJsonArray()) {
            JsonArray list = versions.getAsJsonArray();
            String[] channels = { CHANNEL_AC_SOFTWARE_VERSION, CHANNEL_AC_FIRMWARE_VERSION_1,
                    CHANNEL_AC_FIRMWARE_VERSION_2 };
            for (int i = 0; i < channels.length && i < list.size(); i++) {
                JsonElement entry = list.get(i);
                if (entry.isJsonObject()) {
                    JsonElement v = entry.getAsJsonObject().get("versionNumber");
                    if (v != null && v.isJsonPrimitive()) {
                        updateState(channels[i], new StringType(v.getAsString()));
                    }
                }
            }
        }

        // ── the time of this valid read; reached only when the status parsed ─
        updateState(CHANNEL_AC_LAST_UPDATE, new DateTimeType(polledAt));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private @Nullable JsonObject getCapability(JsonObject root, String capabilityId) {
        JsonElement e = root.get(capabilityId);
        return (e != null && e.isJsonObject()) ? e.getAsJsonObject() : null;
    }

    /** Returns the "value" of an attribute as a number, or null when it is missing, null or not a number. */
    private @Nullable Double numVal(@Nullable JsonObject capability, String attribute) {
        if (capability == null) {
            return null;
        }
        JsonElement val = attrValue(capability, attribute);
        if (val == null || !val.isJsonPrimitive()) {
            return null;
        }
        try {
            return val.getAsDouble();
        } catch (NumberFormatException e) {
            logger.debug("Unexpected {} value: {}", attribute, val);
            return null;
        }
    }

    /** Returns the "value" field of an attribute object, as a String. */
    private @Nullable String strVal(JsonObject capability, String attribute) {
        JsonElement val = attrValue(capability, attribute);
        return (val != null && !val.isJsonNull()) ? val.getAsString() : null;
    }

    /** Returns the raw "value" JsonElement of an attribute object. */
    private @Nullable JsonElement attrValue(JsonObject capability, String attribute) {
        JsonElement attr = capability.get(attribute);
        if (attr == null || !attr.isJsonObject())
            return null;
        return attr.getAsJsonObject().get("value");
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
