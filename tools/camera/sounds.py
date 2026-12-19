"""Звуки фотоаппарата: затвор (щелчок-клац и тихая перемотка) и двойной писк фокуса. Пишет .ogg через ffmpeg."""
import numpy as np, subprocess, os
SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "retrotech", "sounds")
rng = np.random.default_rng(7)

def reson(x, f, q):
    # двухполюсный резонатор
    w = 2 * np.pi * f / SR; r = np.exp(-w / (2 * q))
    a1, a2 = -2 * r * np.cos(w), r * r
    y = np.zeros_like(x); y1 = y2 = 0.0
    for i, v in enumerate(x):
        y0 = v - a1 * y1 - a2 * y2
        y[i] = y0; y2, y1 = y1, y0
    return y

def click(n_ms, freqs, decay):
    n = int(SR * n_ms / 1000); t = np.arange(n) / SR
    burst = rng.standard_normal(n) * np.exp(-t / decay)
    return sum(reson(burst, f, q) * g for f, q, g in freqs)

def place(buf, sig, at):
    i = int(at * SR); buf[i:i + len(sig)] += sig[:len(buf) - i]

def save(name, x):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.9
    raw = (x * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "5", os.path.join(OUT, name + ".ogg")], input=raw, check=True)

# затвор: лёгкий «тик» шторки, через 55 мс упругий «клац», потом короткое жужжание перемотки
buf = np.zeros(int(SR * 0.42))
place(buf, click(40, [(3400, 6, 1.0), (6200, 5, 0.5)], 0.004), 0.0)
place(buf, click(70, [(1500, 8, 1.0), (2900, 7, 0.6), (5200, 5, 0.3)], 0.008) * 1.3, 0.055)
t = np.arange(int(SR * 0.16)) / SR
motor = (np.sign(np.sin(2 * np.pi * 190 * t)) * 0.5 + rng.standard_normal(len(t)) * 0.3)
motor = reson(motor, 900, 3) * np.sin(np.pi * t / t[-1]) ** 2 * 0.05
place(buf, motor, 0.17)
save("camera_shutter", buf)

# фокус: два мягких писка
buf = np.zeros(int(SR * 0.2))
t = np.arange(int(SR * 0.05)) / SR
beep = np.sin(2 * np.pi * 2650 * t) * np.sin(np.pi * t / t[-1]) ** 1.5
place(buf, beep, 0.0); place(buf, beep, 0.085)
save("camera_focus", buf * 0.5)
print("camera sounds ok")
