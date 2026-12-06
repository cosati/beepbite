# Raspberry Pi setup

This guide prepares a Raspberry Pi 3B+ to run BeepBite headless (no monitor or keyboard). It was tested with Raspberry Pi OS Lite (64-bit, based on Debian Trixie). Replace `<user>` with your Pi username and `beepbite` with your hostname if you chose another one.

## 1. What you need

- Raspberry Pi 3B+ (1 GB RAM) and a good power supply (see section 2)
- microSD card, 32 GB or more (an A2-rated 64 GB card was used)
- Raspberry Pi Camera Module with its ribbon cable (tested with Rev 1.3, OV5647)
- A computer on the same network, with Raspberry Pi Imager installed
- Ethernet cable (recommended) or the Wi-Fi name and password

## 2. Power supply (important)

Use the official Raspberry Pi power supply (5.1 V, 2.5 A) or a good fixed 5 V supply rated at least 2.5 A, with a short, thick micro-USB cable. Phone chargers and thin phone cables often cannot deliver enough current. Symptoms of weak power are random crashes, SD card corruption, and the camera failing with "Camera frontend has timed out" errors.

Check power at any time:
```bash
vcgencmd get_throttled
```
`throttled=0x0` is healthy. Any other value means under-voltage or throttling:
- bit 0 (`0x1`): under-voltage now
- bit 2 (`0x4`): throttled now
- bit 16 (`0x10000`): under-voltage has occurred since boot
- bit 18 (`0x40000`): throttling has occurred since boot

For example, `0x50005` means under-voltage and throttling are happening now. Fix the supply before continuing with heavy installs.

## 3. Create an SSH key

Do this once on your computer, not on the Pi.

**Windows (PowerShell):**
```powershell
New-Item -ItemType Directory -Force "$HOME\.ssh"
ssh-keygen -t ed25519 -C "beepbite" -f "$HOME\.ssh\id_ed25519_beepbite"
type $HOME\.ssh\id_ed25519_beepbite.pub
```
Command Prompt does not understand `$HOME` or `mkdir -p`. In Command Prompt use `%USERPROFILE%` instead, or just open PowerShell. If `ssh-keygen` is missing, install the "OpenSSH Client" optional feature in Windows settings.

**Linux or macOS:**
```bash
mkdir -p ~/.ssh && chmod 700 ~/.ssh
ssh-keygen -t ed25519 -C "beepbite" -f ~/.ssh/id_ed25519_beepbite
cat ~/.ssh/id_ed25519_beepbite.pub
```

Set a passphrase. The file ending in `.pub` is the public key and is safe to share. The other file is private: never share it or commit it to Git.

## 4. Flash the SD card

1. Open Raspberry Pi Imager. Device: Raspberry Pi 3. OS: Raspberry Pi OS (other), then Raspberry Pi OS Lite (64-bit). Choose the SD card.
2. In the customisation step, set:
   - hostname `beepbite`
   - a username and password
   - Wi-Fi details and country, if you do not use Ethernet
   - timezone
   - Services: enable SSH, choose "Allow public-key authentication only", and paste your public key
3. Write the card. This erases the card.

## 5. First boot and connecting

1. With the Pi powered off, connect the camera ribbon (see section 8), insert the card, connect Ethernet if you use it, and power on.
2. Wait 3 to 5 minutes on the first boot.
3. From your computer:
   ```powershell
   ping beepbite.local
   ssh -i "$HOME\.ssh\id_ed25519_beepbite" <user>@beepbite.local
   ```
   Type `yes` for the host fingerprint the first time. You should be asked for your key passphrase, not the Pi password.

Optional shortcut: create the file `~/.ssh/config` (Windows: `C:\Users\<you>\.ssh\config`, with no extension) containing:
```
Host beepbite
    HostName beepbite.local
    User <user>
    IdentityFile ~/.ssh/id_ed25519_beepbite
```
After that, `ssh beepbite` and `scp beepbite:~/file .` work.

### If you cannot connect

| Symptom | Cause and fix |
|---|---|
| `ping` cannot find `beepbite.local` | The Pi is not on the network yet. Wait, check the router's device list for the IP, check Wi-Fi details and country, or use Ethernet |
| `Connection refused` on port 22 | SSH is not running yet. Wait 3 more minutes and test with `Test-NetConnection beepbite.local -Port 22`. If it never opens, SSH was not enabled when flashing: reflash with SSH enabled |
| `Identity file ... not accessible` with a literal `$HOME` in the message | You are in Command Prompt. Use PowerShell, or `%USERPROFILE%` in Command Prompt |
| Password prompt instead of key passphrase | The public key was not added in Imager. Add it with `type $HOME\.ssh\id_ed25519_beepbite.pub \| ssh <user>@beepbite.local "mkdir -p ~/.ssh && cat >> ~/.ssh/authorized_keys && chmod 700 ~/.ssh && chmod 600 ~/.ssh/authorized_keys"` |

## 6. Check the system

```bash
hostname
uname -m          # aarch64 means 64-bit
free -h
df -h /
vcgencmd get_throttled
```
Save the `free -h` output as your memory baseline. About 900 MB of total RAM is normal for a 1 GB Pi.

## 7. Update the system

```bash
sudo apt update && sudo apt full-upgrade -y
sudo reboot
```
Reconnect after about a minute.

## 8. Connect and test the camera

Connect the camera with the Pi powered off:
- Lift the black latch on the Pi's CSI connector (between the HDMI port and the audio jack).
- Insert the ribbon straight and fully, with the contacts facing the HDMI port, and press the latch down evenly.
- Do the same at the camera board. Do not fold the ribbon sharply, because creases can break its traces.

Test:
```bash
rpicam-hello --list-cameras
rpicam-still -n -t 1 -o test.jpg
```
`-n` disables the preview, which is needed on a headless Pi. `--list-cameras` should list your sensor (for example `ov5647`).

To look at the picture, copy it to your computer (run this on your computer, not on the Pi):
```powershell
scp beepbite:~/test.jpg $HOME\Desktop\test.jpg
```

| Symptom | Cause and fix |
|---|---|
| `no cameras available` | Reseat the ribbon at both ends, check orientation, try another ribbon |
| Camera is listed, but captures fail with `Camera frontend has timed out` | Most often under-voltage: check `vcgencmd get_throttled` and fix the power supply. If power is fine, reseat or replace the ribbon cable, then suspect the camera board |

Note: the Rev 1.3 camera has a fixed-focus lens set for distance. For barcodes at 10 to 15 cm it needs refocusing, or use an autofocus module such as Camera Module 3.

## 9. Install the hardware libraries

```bash
sudo apt install -y python3-picamera2 --no-install-recommends
sudo apt install -y python3-gpiozero python3-lgpio libzbar0 python3-venv
```
When you create the hardware service's virtual environment later (after the MVP), use `python3 -m venv --system-site-packages` so it can use the `picamera2` installed by apt.

## 10. Install Docker

This uses Docker's official apt repository:
```bash
sudo apt install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/debian/gpg -o /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/debian $(. /etc/os-release && echo $VERSION_CODENAME) stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker $USER
```
Log out and back in, then verify:
```bash
docker --version
docker compose version
docker run --rm hello-world
```

If Docker's repository does not yet support your Debian release, the convenience script is an alternative: `curl -fsSL https://get.docker.com -o get-docker.sh`, read it, then run `sudo sh get-docker.sh`.

Limit container logs so they do not fill the SD card:
```bash
echo '{"log-driver":"json-file","log-opts":{"max-size":"10m","max-file":"3"}}' | sudo tee /etc/docker/daemon.json
sudo systemctl restart docker
```

## 11. Memory baseline

```bash
free -h
swapon --show
```
If there is no swap or compressed swap, install `zram-tools`:
```bash
sudo apt install -y zram-tools
```
Optional: disable Bluetooth if you do not use it, with `sudo systemctl disable --now bluetooth`.

## 12. Next steps

For the MVP, continue with the Docker Compose deployment described in `docs/deployment.md`. Typed barcodes and photo upload need no extra hardware. Wiring and the hardware test scripts (`docs/hardware.md`, `docs/hardware-tests.md`) are for later, once a USB barcode reader or the camera, sensor, LED and buzzer are added.
