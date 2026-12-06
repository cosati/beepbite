# Hardware tests

Small scripts that check each part on its own. Hardware scanning is parked until after the MVP (typed barcodes and photo upload come first), so these tests record what works for later. The USB barcode reader is the planned first hardware step. Run them on the Pi over SSH. Wiring is in `docs/hardware.md` (and in the wiring diagram, `docs/images/beepbite-wiring.svg`). Power the Pi off before changing any wiring.

Test setup: Raspberry Pi 3B+, Raspberry Pi OS Lite 64-bit (Debian Trixie, kernel 6.18), Camera Module Rev 1.3 (OV5647), HW-201 IR sensor, common-cathode RGB LED module, magnetic buzzer. The libraries used are installed in `docs/pi-setup.md`, section 9.

## Results (4 to 6 December 2026)

| Part | Result | Notes |
|---|---|---|
| RGB LED module | Passed | Red, green, blue, yellow and cyan all lit in turn. Brightness of green and blue at 3.3 V was not measured; see "RGB LED brightness" below |
| HW-201 IR sensor | Passed | Detected objects and released correctly, LED followed it. Range tuned with the potentiometer |
| Camera (OV5647) | Captures, focus limited | Captures timed out at first, with under-voltage reported (`throttled=0x50005`) on a weak phone-charger supply. Later it captured successfully (power status then not checked). Photos are blurry from 8 to 20 cm and sharp at about 30 cm. Decoder results are still pending, see "Barcode decoding test" |
| Buzzer | Not tested yet | Needs an NPN transistor, a 1 kilohm resistor and a 1N4148 diode. Script below is untested |
| Docker | Passed | `hello-world` ran, arm64 image |

Open items (all post-MVP): check `vcgencmd get_throttled` with the new 5 V / 2.5 A supply, test the buzzer circuit, record the zbar and zxing-cpp results on the 30 cm photos, and test a USB barcode reader.

## RGB LED test

Wiring: `-` to pin 14 (GND), R to pin 16 (GPIO23), G to pin 13 (GPIO27), B to pin 15 (GPIO22). Match wires to the labels on the module, because pin order differs between modules.

```python
from gpiozero import RGBLED
from time import sleep

led = RGBLED(red=23, green=27, blue=22)
for name, color in [("red", (1, 0, 0)), ("green", (0, 1, 0)), ("blue", (0, 0, 1)),
                    ("yellow", (1, 1, 0)), ("cyan", (0, 1, 1))]:
    print(name)
    led.color = color
    sleep(1)
led.off()
```

Expected: the five colors for one second each, with the name printed as each lights.

### RGB LED brightness

These modules are designed for 5 V boards. Red is normally fine at 3.3 V, but green and blue LEDs need about 3 V themselves, so they can look dim. If green or blue is too dim in daylight, replace the module with three ordinary LEDs, each with its own resistor of about 100 ohm. A single transistor per channel does not fix this on a common-cathode module.

## IR sensor test

Wiring: VCC to pin 1 (3.3V), GND to pin 6, OUT to pin 11 (GPIO17). Use 3.3 V, not 5 V, because OUT would then send 5 V into a 3.3 V input. The output is LOW when an object is detected.

```python
from gpiozero import RGBLED, DigitalInputDevice
from time import sleep

led = RGBLED(red=23, green=27, blue=22)
sensor = DigitalInputDevice(17)   # 0 = object detected

last = None
print("Move your hand in front of the sensor (Ctrl-C to stop)")
while True:
    state = "object" if sensor.value == 0 else "clear"
    if state != last:
        print(state)
        led.color = (1, 0, 0) if state == "object" else (0, 1, 0)
        last = state
    sleep(0.05)
```

Expected: green when nothing is in front, red when something is. The HW-201 also has its own output LED. Turn the blue potentiometer until the sensor reacts to an object at 10 to 15 cm. Test with a real product packet, because dark or matte surfaces reflect less infrared. Bright sunlight or a lamp can cause false triggers.

## Buzzer test (not yet run)

Wiring: GPIO18 (pin 12) through a 1 kilohm resistor to the base of an NPN transistor (2N2222, PN2222A, BC547 or 2N3904; check the datasheet for pin order). Emitter to GND. Collector to the buzzer minus pin. Buzzer plus pin to 3.3V. A 1N4148 diode across the buzzer, with the striped end toward the plus pin. Do not connect the buzzer directly to a GPIO pin.

```python
from gpiozero import PWMOutputDevice
from time import sleep

buzzer = PWMOutputDevice(18, frequency=2700, initial_value=0)

for freq in (1500, 2700, 4000):
    buzzer.frequency = freq
    buzzer.value = 0.5
    sleep(0.3)
    buzzer.off()
    sleep(0.2)
```

Expected: three short beeps at different pitches. A passive buzzer follows the pitch, and an active buzzer gives a similar buzz at every frequency. No sound usually means a wrong transistor pin order or a missing connection to 3.3 V. A weak or odd sound can mean the buzzer is active or the wiring is incorrect.

## Camera test

Power off, connect the ribbon with the contacts facing the HDMI port, then boot.
```bash
vcgencmd get_throttled              # should be 0x0
rpicam-hello --list-cameras         # should list the sensor, e.g. ov5647
rpicam-still -n -t 1 -o test.jpg
```
Copy the picture to your computer to look at it (run on your computer):
```powershell
scp beepbite:~/test.jpg $HOME\Desktop\test.jpg
```

Result on 4 December 2026: the sensor was listed, but captures failed with `Camera frontend has timed out`, while `vcgencmd get_throttled` reported `0x50005` (under-voltage and throttling now). The supply was a phone charger. See `docs/pi-setup.md`, sections 2 and 8, for the diagnosis steps. Later the camera captured successfully.

### Focus and distance (4 and 5 December 2026)

Full resolution shots (`rpicam-still -n -t 1500 --width 2592 --height 1944`) of a product barcode at fixed distances:

| Distance | Result |
|---|---|
| 8, 12, 15, 20 cm | Blurry, no barcode decoded by zbar |
| 25 cm | Softer |
| 30 cm | Sharp, printed digits readable (best) |
| 40 cm | Sharp, but the barcode is small in the frame |

The Rev 1.3 lens is fixed focus, so the useful range is about 30 cm. That is awkward for holding products, which is one reason the camera is not used in the MVP.

## Barcode decoding test (results pending)

Decode the saved photos with two decoders, on the Pi:
```bash
for f in ~/shots2/*.jpg; do echo -n "$f: "; zbarimg --quiet --raw "$f" || echo "no barcode"; done

python3 -m venv --system-site-packages ~/venv
~/venv/bin/pip install zxing-cpp pillow
cat > ~/zxtest.py <<'EOF'
import glob, os
import zxingcpp
from PIL import Image

for path in sorted(glob.glob(os.path.expanduser("~/shots*/*.jpg"))):
    results = zxingcpp.read_barcodes(Image.open(path))
    out = [(r.format.name, r.text) for r in results] or "no barcode"
    print(os.path.basename(path), out)
EOF
~/venv/bin/python ~/zxtest.py
```
Compare the decoded digits with the number printed under the barcode. Results: not recorded yet. Original exit criterion for the camera path: at least 8 of 10 products decode within 3 seconds with a fixed mount, at the working distance of about 30 cm.

## USB barcode reader test (planned)

Plug the reader into a desktop first and scan a product in a text editor: it should type the digits and press Enter. On the Pi, check it appears as a keyboard:
```bash
ls /dev/input/by-id/
```
Then read it with `evdev` (install with `sudo apt install -y python3-evdev`):
```python
from evdev import InputDevice, categorize, ecodes, list_devices

KEYS = {ecodes.KEY_0 + i: str(i) for i in range(10)}
KEYS[ecodes.KEY_0] = "0"
for i, k in enumerate(range(ecodes.KEY_1, ecodes.KEY_9 + 1), start=1):
    KEYS[k] = str(i)

devices = [InputDevice(path) for path in list_devices()]
dev = next(d for d in devices if "barcode" in d.name.lower() or "scanner" in d.name.lower())
print("Using", dev.name)
dev.grab()  # keep the digits out of the console
code = ""
for event in dev.read_loop():
    if event.type == ecodes.EV_KEY and event.value == 1:
        if event.code == ecodes.KEY_ENTER:
            print("scanned:", code)
            code = ""
        elif event.code in KEYS:
            code += KEYS[event.code]
```
If the device name contains neither "barcode" nor "scanner", pick it by the name printed from `list_devices()`. Expected: the digits of each scanned product appear as one line. This script is untested.
