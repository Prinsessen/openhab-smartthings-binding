![SmartThings|545x198](upload://5QJ0Q7X2kdNzD1AcYYAxykcap4q.png)

**This is the beta for openHAB 5.3.** On openHAB 5.0 - 5.2 use the [stable version](https://community.openhab.org/t/169176) instead.

Connect your Samsung SmartThings appliances to openHAB: no hub, no Personal Access Token, no developer registration. You log in once with your Samsung account; the tokens are stored and refreshed automatically.

openHAB 5.3 moved to Jetty 12 / Jakarta EE 10, and a binding built for 5.2 does not start there. This version is built for 5.3 and has the same features as 1.11.0.

> **Beta:** it is built against openHAB 5.3.0 and passes all its unit tests, but it has not yet been confirmed on a running 5.3 system. Please tell me how it goes, here or [on GitHub](https://github.com/Prinsessen/openhab-smartthings-binding/issues).

## Supported things

| Thing type | Description |
|----|----|
| `account` (Bridge) | The Samsung SmartThings account |
| `washer` | Samsung washing machine, incl. combo washer/dryers |
| `television` | Samsung Smart TV |
| `airConditioner` | Samsung air conditioner |
| `presence` | SmartThings phone / presence sensor |
| `lightSensor` | SmartThings illuminance sensor |
| `scene` | Runs a SmartThings scene with a Switch |
| `device` | Any other SmartThings device: its raw status as JSON, for rules and JSONPATH |

All channels, parameters and examples are in the [README](https://github.com/Prinsessen/openhab-smartthings-binding/blob/openhab-5.3/README.md).

## Quick start

```java
Bridge smartthingscloud:account:myaccount "Samsung SmartThings" [ pollingIntervalSeconds=30 ] {
    Thing washer mywasher "Samsung Washing Machine" [ deviceId="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" ]
}
```

1. Add the bridge, in a `.things` file or in the UI.
2. Open `http://localhost:8080/smartthingscloud` in a browser **on the openHAB machine itself**.
3. Click **Authorize with SmartThings** and log in with your Samsung account.
4. The bridge goes ONLINE.

The browser must run on the openHAB machine, because Samsung sends the login back to `http://localhost:61973/finish`. If you only have remote access, forward both ports: `ssh -L 8080:localhost:8080 -L 61973:localhost:61973 user@openhab-host`.

## Coming from 5.2

Remove the old version first; do not have both installed. Things and items stay as they are.

## Resources

* **Download JAR:** [org.openhab.binding.smartthingscloud-2.0.0-beta.3.jar](https://github.com/Prinsessen/openhab-smartthings-binding/releases/download/v2.0.0-beta.3/org.openhab.binding.smartthingscloud-2.0.0-beta.3.jar)
* **Release notes:** [2.0.0-beta.3](https://github.com/Prinsessen/openhab-smartthings-binding/releases/tag/v2.0.0-beta.3)
* **Source code:** [github.com/Prinsessen/openhab-smartthings-binding](https://github.com/Prinsessen/openhab-smartthings-binding/tree/openhab-5.3)
* **License:** EPL-2.0
