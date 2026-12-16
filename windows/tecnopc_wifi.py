"""TécnoPC WiFi para Windows: velocidad de Internet y dispositivos de tu red.

Solo usa la biblioteca estándar de Python (tkinter incluido).
"""
import ctypes
import glob
import html
import json
import os
import re
import socket
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import tkinter as tk
import urllib.request
import webbrowser
from concurrent.futures import ThreadPoolExecutor
from tkinter import messagebox, simpledialog, ttk

BASE = "https://speed.cloudflare.com"
NOWIN = subprocess.CREATE_NO_WINDOW if sys.platform == "win32" else 0
DATA_DIR = os.path.join(os.environ.get("APPDATA", os.path.expanduser("~")), "TecnoPCWiFi")
DATA_FILE = os.path.join(DATA_DIR, "devices.json")


# ---------- Velocidad ----------
def test_ping():
    best = None
    for _ in range(4):
        t0 = time.perf_counter()
        try:
            urllib.request.urlopen(BASE + "/__down?bytes=0", timeout=5).read()
            ms = (time.perf_counter() - t0) * 1000
            best = ms if best is None else min(best, ms)
        except Exception:
            pass
    return best


def _run_workers(worker, n, start, total, cb):
    threads = [threading.Thread(target=worker, daemon=True) for _ in range(n)]
    for t in threads:
        t.start()
    while any(t.is_alive() for t in threads):
        time.sleep(0.25)
        if cb:
            cb(total[0] * 8 / 1e6 / max(time.perf_counter() - start, 0.001))
    return total[0] * 8 / 1e6 / max(time.perf_counter() - start, 0.001)


def test_download(seconds=8, cb=None):
    total, lock = [0], threading.Lock()
    start = time.perf_counter()
    end = start + seconds

    def worker():
        while time.perf_counter() < end:
            try:
                with urllib.request.urlopen(BASE + "/__down?bytes=25000000", timeout=6) as r:
                    while time.perf_counter() < end:
                        b = r.read(65536)
                        if not b:
                            break
                        with lock:
                            total[0] += len(b)
            except Exception:
                break

    return _run_workers(worker, 4, start, total, cb)


def test_upload(seconds=6, cb=None):
    total, lock = [0], threading.Lock()
    chunk = bytes(range(251)) * 4000  # ~1 MB
    start = time.perf_counter()
    end = start + seconds

    def worker():
        while time.perf_counter() < end:
            try:
                req = urllib.request.Request(BASE + "/__up", data=chunk, method="POST")
                urllib.request.urlopen(req, timeout=8).read()
                with lock:
                    total[0] += len(chunk)
            except Exception:
                break

    return _run_workers(worker, 3, start, total, cb)


# ---------- Red ----------
def local_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    finally:
        s.close()


def gateway():
    try:
        out = subprocess.run(["route", "print", "-4", "0.0.0.0"], capture_output=True,
                             text=True, creationflags=NOWIN).stdout
        for line in out.splitlines():
            p = line.split()
            if len(p) >= 3 and p[0] == "0.0.0.0" and p[1] == "0.0.0.0":
                return p[2]
    except Exception:
        pass
    return None


def ping_host(ip):
    try:
        r = subprocess.run(["ping", "-n", "1", "-w", "400", ip], capture_output=True,
                           text=True, creationflags=NOWIN)
        return "TTL=" in r.stdout.upper()
    except Exception:
        return False


def read_arp(prefix):
    result = {}
    try:
        out = subprocess.run(["arp", "-a"], capture_output=True, text=True,
                             creationflags=NOWIN).stdout
    except Exception:
        return result
    rx = re.compile(r"^\s*(\d+\.\d+\.\d+\.\d+)\s+([0-9a-fA-F]{2}(?:-[0-9a-fA-F]{2}){5})\s+\S+")
    for line in out.splitlines():
        m = rx.match(line)
        if not m:
            continue
        ip, mac = m.group(1), m.group(2).upper().replace("-", ":")
        if ip.startswith(prefix) and not mac.startswith(("FF:FF", "01:00:5E")):
            result[ip] = mac
    return result


def hostname(ip):
    try:
        return socket.gethostbyaddr(ip)[0]
    except Exception:
        return ""


def scan(prefix, progress):
    alive = set()

    def probe(i):
        ip = f"{prefix}{i}"
        if ping_host(ip):
            alive.add(ip)
        progress()

    with ThreadPoolExecutor(64) as ex:
        list(ex.map(probe, range(1, 255)))
    arp = read_arp(prefix)
    ips = sorted(alive | set(arp), key=lambda x: int(x.split(".")[-1]))
    with ThreadPoolExecutor(16) as ex:
        names = dict(zip(ips, ex.map(hostname, ips)))
    return [(ip, arp.get(ip), names.get(ip, "")) for ip in ips]


# ---------- Datos guardados ----------
def load_db():
    try:
        with open(DATA_FILE, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {}


def save_db(db):
    os.makedirs(DATA_DIR, exist_ok=True)
    with open(DATA_FILE, "w", encoding="utf-8") as f:
        json.dump(db, f, ensure_ascii=False, indent=2)


# ---------- WiFi guardados (netsh) ----------
def _netsh(*args):
    return subprocess.run(["netsh", "wlan", *args], capture_output=True, text=True,
                          errors="replace", creationflags=NOWIN).stdout


def saved_profiles():
    names = []
    for line in _netsh("show", "profiles").splitlines():
        m = re.match(r"^\s+.+?\s+:\s(.+)$", line)
        if m:
            names.append(m.group(1).strip())
    return names


def current_ssid():
    for line in _netsh("show", "interfaces").splitlines():
        m = re.match(r"^\s*SSID\s*:\s*(.+)$", line)
        if m:
            return m.group(1).strip()
    return None


def get_key(name):
    """Devuelve la clave de un WiFi guardado (None si no hay o falta permiso)."""
    tmp = tempfile.mkdtemp()
    try:
        subprocess.run(["netsh", "wlan", "export", "profile", f"name={name}", "key=clear",
                        f"folder={tmp}"], capture_output=True, creationflags=NOWIN)
        for path in glob.glob(os.path.join(tmp, "*.xml")):
            with open(path, encoding="utf-8", errors="replace") as f:
                m = re.search(r"<keyMaterial>(.*?)</keyMaterial>", f.read(), re.S)
            if m:
                return html.unescape(m.group(1))
        return None
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


# ---------- Tema oscuro suave ----------
BG, PANEL, PANEL2, FG, ACCENT, SEL = "#1e2127", "#272b33", "#323844", "#e6e9ef", "#8ab4f8", "#3b4252"


def lbl(parent, **kw):
    return tk.Label(parent, bg=BG, fg=FG, **kw)


def setup_style():
    st = ttk.Style()
    st.theme_use("clam")
    st.configure(".", background=BG, foreground=FG, fieldbackground=PANEL, font=("Segoe UI", 10))
    st.configure("TFrame", background=BG)
    st.configure("TLabel", background=BG, foreground=FG)
    st.configure("TButton", background=PANEL2, foreground=FG, borderwidth=0, padding=(12, 6))
    st.map("TButton", background=[("active", SEL), ("disabled", PANEL)],
           foreground=[("disabled", "#7b8294")])
    st.configure("TNotebook", background=BG, borderwidth=0)
    st.configure("TNotebook.Tab", background=PANEL, foreground=FG, padding=(16, 8))
    st.map("TNotebook.Tab", background=[("selected", SEL)], foreground=[("selected", ACCENT)])
    st.configure("Treeview", background=PANEL, fieldbackground=PANEL, foreground=FG,
                 rowheight=28, borderwidth=0)
    st.map("Treeview", background=[("selected", SEL)], foreground=[("selected", "#ffffff")])
    st.configure("Treeview.Heading", background=PANEL2, foreground=FG, relief="flat")
    st.configure("Horizontal.TProgressbar", troughcolor=PANEL, background=ACCENT, borderwidth=0)


# ---------- Interfaz ----------
class App(tk.Tk):
    def __init__(self):
        super().__init__()
        self.configure(bg=BG)
        setup_style()
        self.title("TécnoPC WiFi")
        self.geometry("760x520")
        self.db = load_db()
        self.devs = {}
        self.me = ""
        self.gw = None
        nb = ttk.Notebook(self)
        nb.pack(fill="both", expand=True)
        self.t_speed = ttk.Frame(nb)
        self.t_dev = ttk.Frame(nb)
        self.t_wifi = ttk.Frame(nb)
        nb.add(self.t_speed, text="⚡ Velocidad")
        nb.add(self.t_dev, text="📡 Dispositivos")
        nb.add(self.t_wifi, text="🔐 Mi WiFi")
        self.build_speed()
        self.build_devices()
        self.build_wifi()

    def ui(self, fn, *a):
        self.after(0, lambda: fn(*a))

    # --- Velocidad
    def build_speed(self):
        f = self.t_speed
        self.v_down = tk.StringVar(value="--")
        self.v_up = tk.StringVar(value="--")
        self.v_ping = tk.StringVar(value="--")
        self.v_status = tk.StringVar(value="Listo para medir")
        lbl(f, textvariable=self.v_down, font=("Segoe UI", 54, "bold")).pack(pady=(40, 0))
        lbl(f, text="Mbps de descarga", font=("Segoe UI", 12)).pack()
        row = ttk.Frame(f)
        row.pack(pady=20)
        for label, var in (("Subida (Mbps)", self.v_up), ("Ping (ms)", self.v_ping)):
            col = ttk.Frame(row)
            col.pack(side="left", padx=30)
            lbl(col, textvariable=var, font=("Segoe UI", 24)).pack()
            lbl(col, text=label).pack()
        lbl(f, textvariable=self.v_status).pack()
        self.btn_speed = ttk.Button(f, text="Iniciar prueba", command=self.run_speed)
        self.btn_speed.pack(pady=20)

    def run_speed(self):
        self.btn_speed.config(state="disabled")
        for v in (self.v_down, self.v_up, self.v_ping):
            v.set("--")

        def job():
            try:
                self.ui(self.v_status.set, "Midiendo ping...")
                p = test_ping()
                self.ui(self.v_ping.set, "--" if p is None else f"{p:.0f}")
                self.ui(self.v_status.set, "Midiendo descarga...")
                d = test_download(cb=lambda x: self.ui(self.v_down.set, f"{x:.1f}"))
                self.ui(self.v_down.set, f"{d:.1f}")
                self.ui(self.v_status.set, "Midiendo subida...")
                u = test_upload(cb=lambda x: self.ui(self.v_up.set, f"{x:.1f}"))
                self.ui(self.v_up.set, f"{u:.1f}")
                self.ui(self.v_status.set, "Listo")
            except Exception:
                self.ui(self.v_status.set, "Error: revisa tu conexión")
            finally:
                self.ui(lambda: self.btn_speed.config(state="normal"))

        threading.Thread(target=job, daemon=True).start()

    # --- Dispositivos
    def build_devices(self):
        f = self.t_dev
        top = ttk.Frame(f)
        top.pack(fill="x", padx=10, pady=8)
        self.btn_scan = ttk.Button(top, text="Escanear red", command=self.run_scan)
        self.btn_scan.pack(side="left")
        self.v_info = tk.StringVar()
        lbl(top, textvariable=self.v_info).pack(side="left", padx=12)
        self.bar = ttk.Progressbar(f, maximum=254)
        self.bar.pack(fill="x", padx=10)
        cols = ("estado", "nombre", "ip", "mac", "host")
        self.tree = ttk.Treeview(f, columns=cols, show="headings", height=14)
        for c, w in zip(cols, (110, 160, 110, 140, 200)):
            self.tree.heading(c, text=c.capitalize())
            self.tree.column(c, width=w)
        self.tree.pack(fill="both", expand=True, padx=10, pady=8)
        btns = ttk.Frame(f)
        btns.pack(pady=6)
        for text, cmd in (("Poner nombre", self.rename), ("Bloquear / desbloquear", self.toggle_block),
                          ("Copiar MAC", self.copy_mac), ("Abrir router", self.open_router)):
            ttk.Button(btns, text=text, command=cmd).pack(side="left", padx=4)

    def key(self, ip):
        return self.devs[ip][0] or f"ip:{ip}"

    def estado(self, ip):
        if ip == self.me:
            return "Este PC"
        s = self.db.get(self.key(ip))
        if s is None:
            return "⚠ Nuevo"
        return "⛔ Bloqueado" if s.get("blocked") else "✓ Conocido"

    def refresh_row(self, ip):
        s = self.db.get(self.key(ip), {})
        mac, host = self.devs[ip]
        vals = (self.estado(ip), s.get("name", ""), ip, mac or "", host)
        if self.tree.exists(ip):
            self.tree.item(ip, values=vals)
        else:
            self.tree.insert("", "end", iid=ip, values=vals)

    def run_scan(self):
        try:
            self.me = local_ip()
        except Exception:
            messagebox.showwarning("TécnoPC WiFi", "Conéctate a una red primero.")
            return
        self.gw = gateway()
        self.v_info.set(f"Tu IP: {self.me}  •  Router: {self.gw or '?'}")
        prefix = self.me.rsplit(".", 1)[0] + "."
        self.btn_scan.config(state="disabled")
        self.bar["value"] = 0
        self.tree.delete(*self.tree.get_children())
        count = [0]

        def tick():
            count[0] += 1
            self.ui(self.bar.configure, {"value": count[0]})

        def job():
            try:
                found = scan(prefix, tick)
                self.devs = {ip: (mac, host) for ip, mac, host in found}
                self.devs.setdefault(self.me, (None, socket.gethostname()))
                for ip in sorted(self.devs, key=lambda x: int(x.split(".")[-1])):
                    self.ui(self.refresh_row, ip)
            finally:
                self.ui(lambda: self.btn_scan.config(state="normal"))

        threading.Thread(target=job, daemon=True).start()

    def selected(self):
        sel = self.tree.selection()
        if not sel:
            messagebox.showinfo("TécnoPC WiFi", "Selecciona un dispositivo de la lista.")
            return None
        return sel[0]

    def rename(self):
        ip = self.selected()
        if not ip:
            return
        s = self.db.setdefault(self.key(ip), {"name": "", "blocked": False})
        name = simpledialog.askstring("Nombre", f"Nombre para {ip}:", initialvalue=s["name"], parent=self)
        if name is not None:
            s["name"] = name.strip()
            save_db(self.db)
            self.refresh_row(ip)

    def toggle_block(self):
        ip = self.selected()
        if not ip:
            return
        s = self.db.setdefault(self.key(ip), {"name": "", "blocked": False})
        s["blocked"] = not s["blocked"]
        save_db(self.db)
        self.refresh_row(ip)
        if s["blocked"]:
            messagebox.showinfo(
                "Bloqueo en el router",
                "Marcado como bloqueado en esta app.\n\nPara bloquearlo de verdad, entra a tu router "
                "(botón 'Abrir router') y agrega su MAC al filtro de direcciones MAC.\n"
                "Más seguro aún: cambia la contraseña del WiFi.")

    def copy_mac(self):
        ip = self.selected()
        if ip and self.devs[ip][0]:
            self.clipboard_clear()
            self.clipboard_append(self.devs[ip][0])

    def open_router(self):
        if self.gw:
            webbrowser.open(f"http://{self.gw}")
        else:
            messagebox.showinfo("TécnoPC WiFi", "Escanea la red primero para detectar el router.")

    # --- WiFi guardados
    def build_wifi(self):
        f = self.t_wifi
        top = ttk.Frame(f)
        top.pack(fill="x", padx=10, pady=8)
        ttk.Button(top, text="Actualizar", command=self.load_wifi).pack(side="left")
        ttk.Button(top, text="Ejecutar como administrador", command=self.admin).pack(side="left", padx=6)
        self.v_cur = tk.StringVar()
        lbl(f, textvariable=self.v_cur, font=("Segoe UI", 12, "bold")).pack(anchor="w", padx=10)
        self.wtree = ttk.Treeview(f, columns=("red", "estado"), show="headings", height=11)
        self.wtree.heading("red", text="Red guardada")
        self.wtree.heading("estado", text="Estado")
        self.wtree.column("red", width=420)
        self.wtree.column("estado", width=140)
        self.wtree.pack(fill="both", expand=True, padx=10, pady=8)
        row = ttk.Frame(f)
        row.pack()
        ttk.Button(row, text="Mostrar clave", command=self.show_key).pack(side="left", padx=4)
        ttk.Button(row, text="Copiar clave", command=self.copy_key).pack(side="left", padx=4)
        self.v_key = tk.StringVar()
        lbl(f, textvariable=self.v_key, font=("Consolas", 18)).pack(pady=10)
        self.load_wifi()

    def load_wifi(self):
        self.wtree.delete(*self.wtree.get_children())
        self.v_key.set("")
        try:
            cur = current_ssid()
            names = saved_profiles()
        except Exception:
            cur, names = None, []
        self.v_cur.set(f"Conectada ahora: {cur}" if cur else "No estás conectado a WiFi")
        for n in names:
            self.wtree.insert("", "end", iid=n, values=(n, "● Conectada" if n == cur else ""))

    def show_key(self):
        sel = self.wtree.selection()
        if not sel:
            messagebox.showinfo("TécnoPC WiFi", "Selecciona una red de la lista.")
            return
        key = get_key(sel[0])
        if key is None:
            self.v_key.set("")
            messagebox.showinfo(
                "TécnoPC WiFi",
                "No se pudo leer la clave. La red puede ser abierta, o Windows pide permisos: "
                "usa el botón 'Ejecutar como administrador'.")
        else:
            self.v_key.set(key)

    def copy_key(self):
        if self.v_key.get():
            self.clipboard_clear()
            self.clipboard_append(self.v_key.get())

    def admin(self):
        try:
            if getattr(sys, "frozen", False):
                params = ""
            else:
                params = f'"{os.path.abspath(sys.argv[0])}"'
            ret = ctypes.windll.shell32.ShellExecuteW(None, "runas", sys.executable, params, None, 1)
            if ret > 32:
                self.destroy()
        except Exception:
            messagebox.showwarning("TécnoPC WiFi", "No se pudo pedir permisos de administrador.")


if __name__ == "__main__":
    App().mainloop()
