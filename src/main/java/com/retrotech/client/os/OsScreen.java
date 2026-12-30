package com.retrotech.client.os;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.api.OsAddons;
import com.retrotech.api.OsProgram;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.CameraAnim;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.apps.SettingsApp;
import com.retrotech.client.os.apps.TubeApp;
import com.retrotech.client.os.apps.ShopApp;
import com.retrotech.client.os.apps.Widgets;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.Profile;
import com.retrotech.config.OsConfig;
import com.retrotech.net.ModNetwork;
import com.retrotech.shop.Catalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * ParanoidOS. Это не окно поверх игры: каждый кадр система рисуется в экран монитора ({@link MonitorView#SCREEN},
 * 480x320 пикселей), а монитор в мире показывает этот кадр. Сам Screen здесь только ловит мышь и клавиатуру:
 * курсор переводится в пиксели стекла, системный курсор прячется, на мониторе рисуется пиксельный.
 */
public class OsScreen extends Screen {
    private static final ResourceLocation SCAN = OsDraw.tex("scan");
    /** Верх рабочей области (под строкой меню). */
    public static final int TOP = 14;
    private static final float BOOT_S = 0.95F;
    private static boolean scannedOnce;

    public final BlockPos pos;
    private final boolean boot;
    private final long openedAt = System.nanoTime();
    private long closingAt = -1;
    private final float delay;

    final Widgets widgets = new Widgets(this);
    final Launchpad launchpad = new Launchpad(this);
    final LockScreen lock = new LockScreen(this);
    final NotifCenter nc = new NotifCenter(this);
    private final ShopApp food = new ShopApp(this, Catalog.FOOD, ShopApp.Brand.FOOD);
    private final ShopApp tools = new ShopApp(this, Catalog.TOOLS, ShopApp.Brand.TOOLS);
    private final MusicApp music = new MusicApp(this);
    private final SettingsApp settings = new SettingsApp(this);
    private final TubeApp tube = new TubeApp(this);
    private final com.retrotech.client.os.apps.ChatApp chat = new com.retrotech.client.os.apps.ChatApp(this);
    private final com.retrotech.client.os.apps.NotesApp notes = new com.retrotech.client.os.apps.NotesApp(this);
    private final com.retrotech.client.os.apps.CalcApp calc = new com.retrotech.client.os.apps.CalcApp(this);
    private final com.retrotech.client.os.apps.CalendarApp calendar = new com.retrotech.client.os.apps.CalendarApp(this);
    private final com.retrotech.client.os.apps.StoreApp store = new com.retrotech.client.os.apps.StoreApp(this);
    private final com.retrotech.client.os.apps.MailApp mail = new com.retrotech.client.os.apps.MailApp(this);
    private final com.retrotech.client.os.apps.WeatherApp weather = new com.retrotech.client.os.apps.WeatherApp(this);
    private final com.retrotech.client.os.apps.BankApp bank = new com.retrotech.client.os.apps.BankApp(this);
    private final com.retrotech.client.os.apps.PhotosApp photos = new com.retrotech.client.os.apps.PhotosApp(this);
    private final com.retrotech.client.os.apps.PaintApp paint = new com.retrotech.client.os.apps.PaintApp(this);
    private final com.retrotech.client.puzzle.MinesApp mines = new com.retrotech.client.puzzle.MinesApp();
    private final com.retrotech.client.puzzle.SudokuApp sudoku = new com.retrotech.client.puzzle.SudokuApp();
    private final OsApp jigsaw = new com.retrotech.client.jigsaw.JigWindow();
    private final OsApp english = new com.retrotech.client.english.KotoWindow();
    private final OsApp tiles = com.retrotech.client.puzzle.PlayWindow.tiles(), sweets = com.retrotech.client.puzzle.PlayWindow.sweets(), cards = com.retrotech.client.puzzle.PlayWindow.cards();
    /** Все приложения ОС в порядке дока; системные стоят всегда, остальные — если установлены из магазина. */
    public static final String[] IDS;
    /** Встроены только «Настройки» и PearStore (через него ставится всё остальное) и приложения аддонов. */
    public static final java.util.Set<String> SYSTEM;
    public static final Sprite[] ICONS;
    /** Приложения аддонов (см. {@link OsAddons}): в списках идут после своих. */
    private static final java.util.List<OsAddons.App> ADDONS = addons();
    private static java.util.List<OsAddons.App> addons() {
        if (com.retrotech.client.cars.CarLink.on()) {                        // «Автосалон» есть, когда стоит мод «Гараж»
            OsAddons.app(new OsAddons.App("cars", com.retrotech.client.cars.CarLink.ICON, com.retrotech.client.cars.CarsApp::new));
            OsAddons.glass(com.retrotech.client.cars.CarLink.ICON, com.retrotech.client.cars.CarLink.GLYPH);
        }
        return OsAddons.apps();
    }

    static {
        java.util.List<String> ids = new java.util.ArrayList<>(java.util.List.of("food", "tools", "music", "tube", "chat", "mail", "notes", "calc",
                "calendar", "weather", "bank", "photos", "paint", "english", "jigsaw", "mines", "sudoku", "tiles", "sweets", "cards", "store", "settings"));
        java.util.List<Sprite> ic = new java.util.ArrayList<>(java.util.List.of(OsAtlas.APP_FOOD, OsAtlas.APP_TOOLS, OsAtlas.APP_MUSIC, OsAtlas.APP_TUBE,
                OsAtlas.APP_CHAT, OsAtlas.APP_MAIL, OsAtlas.APP_NOTES, OsAtlas.APP_CALC, OsAtlas.APP_CALENDAR, OsAtlas.APP_WEATHER, OsAtlas.APP_BANK,
                OsAtlas.APP_PHOTOS, OsAtlas.APP_PAINT, OsAtlas.APP_ENGLISH, OsAtlas.APP_JIGSAW, OsAtlas.APP_MINES, OsAtlas.APP_SUDOKU,
                OsAtlas.APP_TILES, OsAtlas.APP_SWEETS, OsAtlas.APP_CARDS, OsAtlas.APP_STORE, OsAtlas.APP_SETTINGS));
        java.util.Set<String> sys = new java.util.LinkedHashSet<>(java.util.List.of("store", "settings"));
        for (OsAddons.App a : ADDONS) {
            ids.add(a.id());
            ic.add(a.icon());
            sys.add(a.id());
        }
        IDS = ids.toArray(new String[0]);
        ICONS = ic.toArray(new Sprite[0]);
        SYSTEM = java.util.Collections.unmodifiableSet(sys);
    }
    private final OsApp[] all = withAddons(food, tools, music, tube, chat, mail, notes, calc, calendar, weather, bank, photos, paint, english, jigsaw, mines, sudoku, tiles, sweets, cards, store, settings);

    private OsApp[] withAddons(OsApp... own) {
        java.util.List<OsApp> out = new java.util.ArrayList<>(java.util.List.of(own));
        for (OsAddons.App a : ADDONS) out.add(a.make().apply(this));
        return out.toArray(new OsApp[0]);
    }

    OsApp[] apps = all;
    Sprite[] icons = ICONS;
    private int appsVersion = -1;
    final Shell shell = new Shell(this);
    final Windows windows = new Windows(this);
    final DiscTray disc = new DiscTray(this);
    /** Программа с диска: пока запущена, рабочий стол не рисуется и не получает ввод. */
    private OsProgram program;
    private String programId = "";
    private long programAt;

    /** Мышь в пикселях экрана (или -999, если мимо стекла) и она же с дробной частью — для плавного курсора. */
    private int mouseX = -999, mouseY = -999;
    private double mouseFX, mouseFY;
    private boolean leaving;
    private boolean cursorHidden;
    /** Мышь отдана программе с диска (см. {@link OsProgram#grabs}); где она была в прошлом кадре. */
    private boolean grabbed;
    private double grabX, grabY;

    public OsScreen(BlockPos pos, boolean boot) {
        super(Component.translatable("os.retrotech.name"));
        this.pos = pos.immutable();
        this.boot = boot;
        OsDraw.clearCaches();                              // шрифт могли сменить в настройках игры
        boolean cam = OsConfig.CAMERA.get();
        this.delay = cam ? 0.45F : 0F;
        BlockState state = Minecraft.getInstance().level.getBlockState(pos);
        Direction facing = state.getBlock() instanceof ComputerBlock ? state.getValue(ComputerBlock.FACING) : Direction.NORTH;
        if (cam && state.getBlock() instanceof ComputerBlock) CameraAnim.open(pos, facing);
        MonitorView.SCREEN.prepare();
        MonitorView.show(pos, facing);
        if (!scannedOnce) {
            scannedOnce = true;
            Library.rescan();
        }
        ComputerBlockEntity be = computer();
        java.util.UUID me = Minecraft.getInstance().player.getUUID();
        if (be != null && !be.users().isEmpty() && !be.knows(me)) lock.choose(be.users().get(0).name(), false);      // чужой компьютер: войти или гостем
        else {
            if (be != null && (be.number() == 0 || !be.knows(me))) PacketDistributor.sendToServer(new ModNetwork.Login(this.pos, true));
            if (OsConfig.LOCK_ON_OPEN.get()) lock.lockNow();
        }
        Desk.use(be == null ? 0 : be.number());
        com.retrotech.client.tube.VideoWarm.start();      // NewPipe и FFmpeg грузятся в фоне, пока на рабочем столе
        for (OsAddons.App a : ADDONS) Desk.pinNew(a.id());       // приложение аддона впервые на этом компьютере — в док
    }

    /** Компьютер, за которым сидим. */
    public BlockPos pos() {
        return pos;
    }

    private ComputerBlockEntity computer() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? be : null;
    }

    /** Войти на этом компьютере в свой аккаунт или гостем. */
    void enter(boolean guest) {
        Profile.guest(guest);
        ComputerBlockEntity be = computer();
        if (guest) Desk.use(0);
        else {
            if (be != null) Desk.use(be.number());
            PacketDistributor.sendToServer(new ModNetwork.Login(pos, true));
        }
        rebuildApps();
    }

    /** Выйти из аккаунта: компьютер забывает игрока и снова спрашивает, кто за ним. */
    void logout() {
        for (OsApp a : all) if (windows.running(a)) close(a);
        ComputerBlockEntity be = computer();
        PacketDistributor.sendToServer(new ModNetwork.Login(pos, false));
        String owner = "";
        java.util.UUID me = Minecraft.getInstance().player.getUUID();
        if (be != null) for (var u : be.users()) if (owner.isEmpty() && !u.id().equals(me)) owner = u.name();
        shell.closePopover();
        launchpad.close();
        lock.choose(owner, true);
    }

    /** Диск только что вставили: когда ОС загрузится, сразу показать его карточку. */
    public void discInserted() {
        disc.autoplay();
    }

    /** Невидимая ОС для прогрева: без камеры, монитора и звуков. */
    private OsScreen() {
        super(Component.translatable("os.retrotech.name"));
        pos = BlockPos.ZERO;
        boot = false;
        delay = 0;
    }

    /**
     * По шагу на рабочий стол и на каждое установленное приложение (см. {@link WarmUp}). opened() не вызывается, поэтому
     * на сервере ничего не меняется. PearTube пропускаем: его первый кадр полез бы в сеть.
     */
    static java.util.List<java.util.function.Consumer<GuiGraphics>> warmSteps() {
        OsScreen os = new OsScreen();
        java.util.List<java.util.function.Consumer<GuiGraphics>> out = new java.util.ArrayList<>();
        out.add(g -> {
            os.rebuildApps();
            os.draw(g, -999, -999, 0, 10);
        });
        for (OsApp a : os.all) {
            if (a == os.tube || !os.installed(os.idOf(a))) continue;
            out.add(g -> {
                a.setSize(a.defaultWidth(), a.defaultHeight());
                try {
                    a.render(g, -999, -999, 0);
                } finally {
                    if (a == os.paint) a.closed();               // отпустить текстуру холста
                }
            });
        }
        return out;
    }

    public static String hashPin(String pin) {
        return LockScreen.hash(pin);
    }

    public void lockNow() {
        lock.lock();
    }

    /** Название приложения по значку (для группировки уведомлений). */
    String appNameFor(Sprite icon) {
        for (int k = 0; k < ICONS.length; k++) if (ICONS[k] == icon) return all[k].title();
        if (icon == OsAtlas.APP_LAUNCHPAD) return "ParanoidOS";
        return OsDraw.tr("os.retrotech.name");
    }

    /** Открыть приложение по значку уведомления. */
    void openByIcon(Sprite icon) {
        for (int k = 0; k < ICONS.length; k++) if (ICONS[k] == icon && installed(IDS[k])) {
            open(all[k]);
            return;
        }
    }

    @Override
    protected void init() {
        // экран монитора занимает долю кадра, при которой 1 пиксель ОС = целое число пикселей окна игры
        var w = Minecraft.getInstance().getWindow();
        int unit = Math.max(1, (int) Math.floor(Math.min(w.getWidth() / (double) OsDraw.W, w.getHeight() / (double) OsDraw.H) * 0.94));
        CameraAnim.setScreenFraction((double) OsDraw.H * unit / w.getHeight());
    }

    // ------------------------------------------------------------------ apps and windows
    int index(OsApp app) {
        for (int k = 0; k < apps.length; k++) if (apps[k] == app) return k;
        return -1;
    }

    /**
     * Док: закреплённые (в порядке игрока) — если установлены или качаются, затем запущенные незакреплённые.
     * Пересобирается каждый кадр (дёшево); удалённые приложения закрывают свои окна.
     */
    private void rebuildApps() {
        if (appsVersion != Installed.version) {
            appsVersion = Installed.version;
            for (int k = 0; k < IDS.length; k++) {
                String id = IDS[k];
                if (Installed.downloading(id)) Desk.pin(id);                 // качается — сразу в доке
                if (!installed(id) && !Installed.downloading(id) && windows.find(all[k]) != null) windows.close(windows.find(all[k]));
            }
        }
        java.util.List<OsApp> a = new java.util.ArrayList<>();
        java.util.List<Sprite> ic = new java.util.ArrayList<>();
        for (String id : Desk.dock()) {
            int k = java.util.Arrays.asList(IDS).indexOf(id);
            if (k < 0 || a.contains(all[k]) || a.size() >= Desk.MAX_DOCK) continue;
            if (installed(id) || Installed.downloading(id)) {
                a.add(all[k]);
                ic.add(ICONS[k]);
            }
        }
        for (int k = 0; k < IDS.length; k++) {
            if (!a.contains(all[k]) && windows.running(all[k]) && a.size() < Desk.MAX_DOCK) {
                a.add(all[k]);
                ic.add(ICONS[k]);
            }
        }
        if (Shell.APPS != a.size() + 1 || !a.equals(java.util.Arrays.asList(apps))) {
            apps = a.toArray(new OsApp[0]);
            icons = ic.toArray(new Sprite[0]);
            Shell.layoutDock(apps.length);
        }
    }

    /** Все приложения, что есть на компьютере (для Launchpad), в порядке IDS. */
    public java.util.List<OsApp> allInstalled() {
        java.util.List<OsApp> out = new java.util.ArrayList<>();
        for (int k = 0; k < IDS.length; k++) if (installed(IDS[k]) || Installed.downloading(IDS[k])) out.add(all[k]);
        return out;
    }

    public Sprite iconOf(OsApp app) {
        int k = java.util.Arrays.asList(all).indexOf(app);
        return k >= 0 ? ICONS[k] : OsAtlas.APP_SETTINGS;
    }

    public boolean removable(String id) {
        return !SYSTEM.contains(id) && Installed.has(id);
    }

    /** Страница приложения в PearStore (remove — сразу спросить об удалении). */
    public void showInStore(String id, boolean remove) {
        if (remove) store.askRemoveFromOutside(id);
        else store.show(id);
        open(store);
    }

    /** Точка окна приложения — в пикселях экрана. */
    public int[] toScreen(OsApp app, int x, int y) {
        Windows.Win w = windows.find(app);
        return w == null ? new int[] {x, y} : new int[] {w.x + x, w.y + y};
    }

    public void openContext(int x, int y, java.util.List<MenuItem> items) {
        shell.context(x, y, items);
    }

    public String idOf(OsApp app) {
        for (int k = 0; k < all.length; k++) if (all[k] == app) return IDS[k];
        return "";
    }

    public OsApp app(String id) {
        for (int k = 0; k < IDS.length; k++) if (IDS[k].equals(id)) return all[k];
        return null;
    }

    /** Приложение ещё качается: 0..1, иначе −1. */
    public float downloadProgress(OsApp app) {
        return Installed.progress(idOf(app));
    }

    public boolean installed(String id) {
        return SYSTEM.contains(id) || Installed.has(id);
    }

    /** Открыть по id (если установлено). */
    public void openId(String id) {
        OsApp a = app(id);
        if (a != null && installed(id)) open(a);
    }

    public boolean maximized(OsApp app) {
        return windows.maximized(app);
    }

    public void toggleMaximize(OsApp app) {
        windows.toggleMax(app);
    }

    public MusicApp music() {
        return music;
    }

    public OsApp front() {
        return windows.frontApp();
    }

    public boolean running(OsApp app) {
        return windows.running(app);
    }

    public void open(OsApp app) {
        click();
        shell.closePopover();
        windows.open(app, java.util.Arrays.asList(all).indexOf(app));
    }

    public void openApp(int index) {
        rebuildApps();
        if (index >= 0 && index < apps.length) open(apps[index]);
    }

    public void openSettings(int page) {
        settings.page(page);
        open(settings);
    }

    public void minimize() {
        click();
        windows.minimize(windows.front());
    }

    public void close(OsApp app) {
        click();
        windows.close(windows.find(app));
    }

    /** Уведомление от приложения (значок берётся из дока). */
    public void notify(OsApp app, String title, String body) {
        int k = index(app);
        shell.notify(k >= 0 ? icons[k] : iconOf(app), title, body);
    }

    /** Уведомление с произвольным значком (напоминание календаря и т. п.). */
    public void notifyIcon(Sprite icon, String title, String body) {
        shell.notify(icon, title, body);
    }

    public com.retrotech.client.os.apps.ChatApp chat() {
        return chat;
    }

    public TubeApp tube() {
        return tube;
    }

    /** Новое сообщение в «Чирике»: щелчок по баннеру открывает беседу. */
    public void notifyChat(int conv, String title, String body) {
        shell.notify(OsAtlas.APP_CHAT, title, body, () -> {
            chat.openRoom(conv);
            open(chat);
        });
    }

    /** Уведомление о доставке от нужного магазина (номера — в {@code Order}). */
    public void notifyShop(int shop, String title, String body) {
        OsApp from = food;
        for (OsApp a : all) if (a instanceof ShopApp s && s.brand().shopIndex() == shop) from = a;
        notify(from, title, body);
    }

    /** Сколько раз приложения «нажали кнопку» (по звуку щелчка): по нему окно отличает кнопку от пустого заголовка. */
    int clicks;
    private int shownWall = -1, fromWall = -1;
    private long wallAt;

    public void click() {
        clicks++;
        if (OsConfig.CLICKS.get()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.18F));
        }
    }

    public int wallpaper() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? be.wallpaper() : 0;
    }

    /** Обои с фото на этот кадр ({обои, размытые}) или null. */
    private net.minecraft.resources.ResourceLocation[] photoWall;

    /** Обои из «Фото» для этого компьютера (null — вернуть обычные). */
    public void setPhotoWallpaper(String key) {
        com.retrotech.client.camera.Photos.setPcWall(pos, key);
    }

    public void setWallpaper(int index) {
        com.retrotech.client.camera.Photos.setPcWall(pos, null);
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(pos) instanceof ComputerBlockEntity be) be.setWallpaperClient(index);
        PacketDistributor.sendToServer(new ModNetwork.Wallpaper(pos, index));
    }

    public void shutdown() {
        if (closingAt >= 0) return;
        click();
        if (!MusicPlayer.phone) MusicPlayer.stop();      // музыка с телефона играет дальше
        PacketDistributor.sendToServer(new ModNetwork.Power(pos, false));
        closingAt = System.nanoTime();
    }

    public void checkoutResult(int code) {
        for (OsApp a : all) if (a instanceof ShopApp s) s.checkoutResult(code);
    }

    /** Точка закрыта окном (для подсветки виджетов на рабочем столе). */
    boolean covered(int x, int y) {
        return windows.covers(x, y);
    }

    // ------------------------------------------------------------------ rendering: into the monitor
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    /** Сам Screen ничего не рисует: кадр ОС готовится в начале кадра игры ({@link #renderMonitor}). */
    @Override
    public void render(GuiGraphics screen, int guiX, int guiY, float partialTick) {}

    /**
     * Кадр ОС — в самом начале кадра игры, до мира: монитор показывает свежий кадр без отставания, а мышь берётся
     * точной (в пикселях окна, а не в округлённых единицах GUI) — курсор и перетаскивание идут плавно.
     */
    public void renderMonitor(float partialTick) {
        float t = (System.nanoTime() - openedAt) / 1e9F - delay;
        if (closingAt >= 0 && (System.nanoTime() - closingAt) / 1e9F > 0.05F) {
            onClose();                                     // само схлопывание кинескопа играет на мониторе в мире
            return;
        }
        var mc = Minecraft.getInstance();
        var win = mc.getWindow();
        double gx = mc.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth());
        double gy = mc.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight());
        renderAt(gx, gy, partialTick, t);
    }

    /** Кадр ОС при мыши в (gx, gy) единиц GUI. */
    public void renderAt(double gx, double gy, float partialTick) {
        renderAt(gx, gy, partialTick, (System.nanoTime() - openedAt) / 1e9F - delay);
    }

    private void renderAt(double gx, double gy, float partialTick, float t) {
        String done = Installed.tick();
        rebuildApps();
        if (done != null) {                                   // докачалось — значок подпрыгивает, приходит уведомление
            OsApp a = app(done);
            if (a != null) {
                Desk.pin(done);
                shell.bounce(a);
                shell.notify(ICONS[java.util.Arrays.asList(IDS).indexOf(done)], a.title(), OsDraw.tr("os.retrotech.store.installed"));
            }
        }
        double[] m = grab() ? null : MonitorView.mapF(gx, gy);
        mouseX = m != null ? (int) Math.floor(m[0]) : -999;
        mouseY = m != null ? (int) Math.floor(m[1]) : -999;
        if (m != null) {
            mouseFX = m[0];
            mouseFY = m[1];
        }
        if (!grabbed) setCursorHidden(m != null);

        Theme.update();
        Glass.update(wallpaper());
        photoWall = com.retrotech.client.camera.Photos.pcWall(pos) == null ? null : com.retrotech.client.camera.Photos.wall(com.retrotech.client.camera.Photos.pcWall(pos));
        if (photoWall != null) Glass.overrideBlur(photoWall[1]);
        if (program != null) {
            lock.lastInput = System.nanoTime();                    // во время игры экран сам не блокируется
            if (program.finished()) closeProgram();
            else if (!disc.has(programId)) {
                closeProgram();
                notifyIcon(OsAtlas.APP_LAUNCHPAD, OsDraw.tr("os.retrotech.disc.gone.t"), OsDraw.tr("os.retrotech.disc.gone"));
            }
        }
        int idle = OsConfig.LOCK_IDLE.get();
        if (idle > 0 && !lock.locked() && System.nanoTime() - lock.lastInput > idle * 60_000_000_000L) lock.lock();
        GuiGraphics g = MonitorView.SCREEN.begin();
        if (t < 0) {
            OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, 0xFF000000);
        } else {
            // управляемый режим: заливки и текст копятся и уходят пачками, а не по одной на вызов
            final float tt = t;
            g.drawManaged(() -> draw(g, mouseX, mouseY, partialTick, tt));
            SpriteBatch.flush();
        }
        MonitorView.SCREEN.opaque(g);
        MonitorView.SCREEN.end(g);
    }

    // ------------------------------------------------------------------ программа с диска
    public boolean programRunning() {
        return program != null;
    }

    /** Запустить программу с диска; ошибка запуска не роняет игру — только сообщение. */
    void launch(OsAddons.Program p) {
        closeProgram();
        shell.closePopover();
        try {
            program = p.make().apply(this);
            programId = p.id();
            programAt = System.nanoTime();
        } catch (RuntimeException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().error("ParanoidOS: disc program {} failed to start", p.id(), e);
            program = null;
            notifyIcon(p.icon(), OsDraw.tr("os.retrotech.disc.failed.t"), OsDraw.tr("os.retrotech.disc.failed"));
        }
    }

    private void closeProgram() {
        if (program == null) return;
        OsProgram p = program;
        program = null;
        programAt = System.nanoTime();
        p.stop();
    }

    private void drawProgram(GuiGraphics g, float t) {
        OsProgram p = program;
        try {
            p.render(g, mouseX > -999 ? mouseFX : -999, mouseX > -999 ? mouseFY : -999);
        } catch (RuntimeException | LinkageError e) {              // сломалась программа — закрываем её, а не игру
            com.mojang.logging.LogUtils.getLogger().error("ParanoidOS: disc program {} crashed", programId, e);
            closeProgram();
            notifyIcon(OsAtlas.APP_LAUNCHPAD, OsDraw.tr("os.retrotech.disc.failed.t"), OsDraw.tr("os.retrotech.disc.failed"));
        }
        float in = (System.nanoTime() - programAt) / 1e9F / 0.35F;
        if (in < 1) OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, (int) ((1 - Anim.easeOut(Math.max(0, in))) * 255) << 24);
    }

    private void draw(GuiGraphics g, int mx, int my, float pt, float t) {
        if (program != null && !lock.locked()) {
            drawProgram(g, t);
            overlays(g, mx, my, t);
            return;
        }
        if (lock.opaque()) {                                 // заблокировано: стол под замком не рисуем вовсе
            OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, 0xFF000000);
            lock.render(g, mx, my);
            overlays(g, mx, my, t);
            return;
        }
        boolean popover = shell.popoverOpen();
        int hx = popover ? -999 : mx, hy = popover ? -999 : my;   // под открытым меню ничего не подсвечивается
        boolean overChrome = shell.overChrome(mx, my);

        OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, 0xFF000000);
        int wall = Mth.clamp(wallpaper(), 0, OsAtlas.WALLPAPERS.length - 1);
        // смена обоев — плавный переход (0,5 с), потом снова одна картинка
        if (wall != shownWall) {
            if (shownWall >= 0) {
                fromWall = shownWall;
                wallAt = System.nanoTime();
            }
            shownWall = wall;
        }
        float wa = fromWall >= 0 ? (System.nanoTime() - wallAt) / 5e8F : 1;
        if (photoWall != null) {
            OsDraw.image(g, photoWall[0], 0, 0, OsDraw.W, OsDraw.H);
        } else if (wa < 1) {
            OsDraw.image(g, OsDraw.tex("wall_" + OsAtlas.WALLPAPERS[fromWall]), 0, 0, OsDraw.W, OsDraw.H);
            OsDraw.tint(1, 1, 1, Anim.easeOut(wa));
            OsDraw.image(g, OsDraw.tex("wall_" + OsAtlas.WALLPAPERS[wall]), 0, 0, OsDraw.W, OsDraw.H);
            OsDraw.untint();
        } else {
            fromWall = -1;
            OsDraw.image(g, OsDraw.tex("wall_" + OsAtlas.WALLPAPERS[wall]), 0, 0, OsDraw.W, OsDraw.H);
        }
        boolean edit = widgets.editing(), lp = launchpad.visible();
        if (!lp) widgets.render(g, (!edit && covered(mx, my)) || overChrome ? -999 : hx, hy, pt);
        if (!lp && !edit) disc.renderIcon(g, covered(mx, my) || overChrome || disc.cardOpen() ? -999 : hx, hy);
        if (!edit) windows.render(g, overChrome || lp ? -999 : hx, hy, pt);
        if (edit) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            widgets.renderGallery(g, overChrome ? -999 : hx, hy, pt);
            g.pose().popPose();
        }
        if (lp || launchpad.fading()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            launchpad.render(g, overChrome ? -999 : hx, hy, pt);
            g.pose().popPose();
        }

        if (disc.cardOpen()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 270);
            disc.renderCard(g, overChrome ? -999 : hx, hy);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        shell.render(g, mx, my, pt);
        g.pose().popPose();
        if (nc.visible()) nc.render(g, mx, my);
        float out = programAt == 0 ? 1 : (System.nanoTime() - programAt) / 1e9F / 0.3F;     // вышли из программы — стол проявляется
        if (out < 1) OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, (int) ((1 - Anim.easeOut(Math.max(0, out))) * 255) << 24);
        if (lock.visible()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 450);
            lock.render(g, mx, my);
            g.pose().popPose();
        }
        overlays(g, mx, my, t);
    }

    private void overlays(GuiGraphics g, int mx, int my, float t) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        com.retrotech.api.OsGuests.draw(g, OsDraw.W, OsDraw.H, false);
        if (OsConfig.CRT.get()) OsDraw.image(g, SCAN, 0, 0, OsDraw.W, OsDraw.H);
        int dim = (int) ((100 - OsConfig.BRIGHTNESS.get()) * 0.0055F * 255);
        if (dim > 0) OsDraw.rawFill(g, 0, 0, OsDraw.W, OsDraw.H, dim << 24);
        power(g, t);
        if (mx > -999 && !busy() && !(program != null && program.ownCursor())) cursor(g, mx, my);
        g.pose().popPose();
    }

    /** Пиксельный курсор: стрелка или стрелки изменения размера над краями окон. */
    private void cursor(GuiGraphics g, int x, int y) {
        int kind = lock.locked() || shell.popoverOpen() || shell.overChrome(x, y) ? Windows.CUR_ARROW : windows.cursorAt(x, y);
        Sprite s = switch (kind) {
            case Windows.CUR_H -> OsAtlas.CUR_H;
            case Windows.CUR_V -> OsAtlas.CUR_V;
            case Windows.CUR_D1 -> OsAtlas.CUR_D1;
            case Windows.CUR_D2 -> OsAtlas.CUR_D2;
            default -> OsAtlas.CUR_ARROW;
        };
        // курсор стоит в точной позиции мыши (с долями пикселя): экран рисуется подробнее холста
        g.pose().pushPose();
        g.pose().translate((float) (mouseFX - x), (float) (mouseFY - y), 0);
        if (kind == Windows.CUR_ARROW) OsDraw.sprite(g, s, x - 1, y - 1);
        else OsDraw.sprite(g, s, x - s.w() / 2, y - s.h() / 2);
        g.pose().popPose();
    }

    /** Отдать мышь программе или забрать назад; пока отдана — передаём ей движение. */
    private boolean grab() {
        boolean want = program != null && !lock.locked() && !busy() && program.grabs() && Minecraft.getInstance().isWindowActive();
        if (want != grabbed) grabbed(want);
        else if (grabbed) {
            var mouse = Minecraft.getInstance().mouseHandler;
            double x = mouse.xpos(), y = mouse.ypos();
            if (x != grabX || y != grabY) program.look(x - grabX, y - grabY);
            grabX = x;
            grabY = y;
        }
        return grabbed;
    }

    private void grabbed(boolean on) {
        if (grabbed == on) return;
        grabbed = on;
        var mc = Minecraft.getInstance();
        long handle = mc.getWindow().getWindow();
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, on ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
        if (!on) GLFW.glfwSetCursorPos(handle, mc.getWindow().getScreenWidth() / 2.0, mc.getWindow().getScreenHeight() / 2.0);
        cursorHidden = false;
        grabX = mc.mouseHandler.xpos();
        grabY = mc.mouseHandler.ypos();
    }

    private void setCursorHidden(boolean hide) {
        if (hide == cursorHidden) return;
        cursorHidden = hide;
        long handle = Minecraft.getInstance().getWindow().getWindow();
        GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    /** Загрузка: полоса ЭЛТ раскрывается, затем фирменный глаз и полоса прогресса. Выключение: схлопывание в линию. */
    private void power(GuiGraphics g, float t) {
        int W = OsDraw.W, H = OsDraw.H;
        boolean crt = OsConfig.CRT.get();
        if (closingAt >= 0) {
            float k = Mth.clamp((System.nanoTime() - closingAt) / 1e9F / 0.3F, 0, 1);
            int h = (int) (H / 2 * (1 - k * k));
            OsDraw.rawFill(g, 0, 0, W, H / 2 - h, 0xFF000000);
            OsDraw.rawFill(g, 0, H / 2 + h, W, H, 0xFF000000);
            if (k > 0.7F) OsDraw.rawFill(g, 0, H / 2 - 1, W, H / 2 + 1, 0xFFE8F8FF);
            return;
        }
        if (!boot) {
            if (t < 0.2F) OsDraw.rawFill(g, 0, 0, W, H, (int) ((1 - Anim.easeOut(t / 0.2F)) * 255) << 24);
            return;
        }
        if (crt && t < 0.5F) {
            OsDraw.rawFill(g, 0, 0, W, H, 0xFF000000);
            if (t < 0.22F) {
                int w = (int) (W / 2 * Anim.easeOut(t / 0.22F));
                OsDraw.rawFill(g, W / 2 - w, H / 2 - 1, W / 2 + w, H / 2 + 1, 0xFFE8F8FF);
            } else {
                float k = (t - 0.22F) / 0.28F;
                int h = (int) (H / 2 * Anim.easeOut(k));
                OsDraw.rawFill(g, 0, H / 2 - h, W, H / 2 + h, (int) ((1 - k) * 160) << 24 | 0xE8F8FF);
            }
            return;
        }
        float s = t - (crt ? 0.5F : 0F);
        float a = s < BOOT_S ? 1 : 1 - (s - BOOT_S) / 0.3F;
        if (a <= 0) return;
        int alpha = (int) (Mth.clamp(a, 0, 1) * 255);
        OsDraw.rawFill(g, 0, 0, W, H, alpha << 24);
        Sprite logo = OsAtlas.BRAND;
        float rise = Anim.easeOut(Math.min(1, s / 0.45F));
        OsDraw.tint(1, 1, 1, Mth.clamp(a * rise, 0, 1));
        g.pose().pushPose();
        g.pose().translate(0, 8 * (1 - rise), 0);
        OsDraw.sprite(g, logo, W / 2 - logo.w() * 3 / 2, 92, 3);
        g.pose().popPose();
        OsDraw.untint();
        int white = alpha << 24 | 0xFFFFFF;
        float p = Anim.easeInOut(Mth.clamp(s / (BOOT_S - 0.15F), 0, 1));
        OsDraw.pill(g, W / 2 - 40, 196, 80, 4, alpha / 4 << 24 | 0xFFFFFF);
        if (p > 0.05F) OsDraw.pill(g, W / 2 - 40, 196, Math.max(4, Math.round(80 * p)), 4, white);
    }

    // ------------------------------------------------------------------ input (coordinates come from the monitor)
    private boolean busy() {
        float t = (System.nanoTime() - openedAt) / 1e9F - delay;
        float bootLen = boot ? (OsConfig.CRT.get() ? 0.5F : 0F) + BOOT_S : 0.1F;
        return closingAt >= 0 || t < bootLen;
    }

    private int[] at(double gx, double gy) {
        return MonitorView.map(gx, gy);
    }

    @Override
    public boolean mouseClicked(double gx, double gy, int button) {
        if (busy()) return true;
        if (grabbed && program != null) {
            lock.lastInput = System.nanoTime();
            program.press(OsDraw.W / 2.0, OsDraw.H / 2.0, button);
            return true;
        }
        int[] p = at(gx, gy);
        if (p == null) {
            shell.closePopover();
            return true;
        }
        int x = p[0], y = p[1];
        lock.lastInput = System.nanoTime();
        if (lock.locked()) {
            if (button == 0) lock.click(x, y);
            return true;
        }
        if (program != null) {
            double[] f = MonitorView.mapF(gx, gy);
            if (f != null) program.press(f[0], f[1], button);
            return true;
        }
        if (button == 1) {
            rightClick(x, y);
            return true;
        }
        if (button != 0) return true;
        if (disc.cardOpen() && !shell.popoverOpen() && disc.clickCard(x, y)) return true;
        if (shell.click(x, y)) return true;
        if (launchpad.visible()) {
            launchpad.click(x, y);
            return true;
        }
        if (widgets.editing()) {
            widgets.press(x, y);
            return true;
        }
        if (windows.click(x, y)) return true;
        if (disc.press(x, y)) return true;
        widgets.press(x, y);
        return true;
    }

    /** Правая кнопка: контекстное меню дока, Launchpad, виджета или рабочего стола. */
    private void rightClick(int x, int y) {
        if (shell.popoverOpen()) shell.closePopover();
        java.util.List<MenuItem> items = shell.dockMenu(x, y);
        if (items == null && y < 13) return;
        if (items == null && launchpad.visible()) items = launchpad.menu(x, y);
        if (items == null && !widgets.editing() && covered(x, y)) {         // по окну — у приложений своё
            windows.rightClick(x, y);
            return;
        }
        if (items == null) items = disc.menu(x, y);
        if (items == null) items = widgets.menu(x, y);
        if (items == null) items = desktopMenu();
        if (!items.isEmpty()) {
            click();
            shell.context(x, y, items);
        }
    }

    private java.util.List<MenuItem> desktopMenu() {
        java.util.List<MenuItem> items = new java.util.ArrayList<>();
        items.add(MenuItem.of(OsDraw.tr("os.retrotech.ctx.edit_widgets"), OsAtlas.G_APPEARANCE, widgets::startEditing));
        items.add(MenuItem.of("Launchpad", OsAtlas.G_GRID, launchpad::open));
        items.add(MenuItem.SEP);
        items.add(MenuItem.of(OsDraw.tr("os.retrotech.ctx.next_wall"), OsAtlas.G_IMAGE,
                () -> setWallpaper((wallpaper() + 1) % OsAtlas.WALLPAPERS.length)));
        items.add(MenuItem.of(OsDraw.tr("os.retrotech.ctx.wallpapers"), OsAtlas.G_GEAR, () -> openSettings(0)));
        return items;
    }

    @Override
    public boolean mouseDragged(double gx, double gy, int button, double dragX, double dragY) {
        if (button != 0 || busy() || lock.locked()) return true;
        if (program != null) {
            double[] f = MonitorView.mapF(gx, gy);
            if (f != null) program.drag(f[0], f[1]);
            return true;
        }
        int[] p = at(gx, gy);
        if (p == null) return true;
        if (shell.drag(p[0], p[1])) return true;
        if (disc.drag(p[0], p[1])) return true;
        if (widgets.drag(p[0], p[1])) return true;
        if (launchpad.visible()) return true;
        windows.drag(p[0], p[1]);
        return true;
    }

    @Override
    public boolean mouseReleased(double gx, double gy, int button) {
        int[] p = at(gx, gy);
        int x = p != null ? p[0] : mouseX, y = p != null ? p[1] : mouseY;
        if (program != null) {
            program.release(x, y);
            return true;
        }
        shell.release(x, y);
        disc.release();
        widgets.release(x, y);
        windows.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double gx, double gy, double scrollX, double scrollY) {
        if (busy() || shell.popoverOpen()) return true;
        int[] p = at(gx, gy);
        if (p == null || lock.locked()) return true;
        lock.lastInput = System.nanoTime();
        if (program != null) {
            program.scroll(p[0], p[1], scrollY);
            return true;
        }
        if (nc.contains(p[0], p[1])) nc.scroll(scrollY);
        else if (launchpad.visible()) launchpad.scroll(scrollY);
        else if (widgets.editing()) widgets.scroll(p[0], p[1], scrollY);
        else windows.scroll(p[0], p[1], scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        lock.lastInput = System.nanoTime();
        if (lock.locked() && closingAt < 0 && !busy()) {
            if (lock.key(keyCode)) return true;
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        // Ctrl+Shift+Q — заблокировать экран (как Ctrl+Cmd+Q на маке)
        if (keyCode == InputConstants.KEY_Q && (modifiers & 2) != 0 && (modifiers & 1) != 0 && !busy()) {
            lock.lock();
            return true;
        }
        if (program != null && !busy()) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                if (!program.escape()) closeProgram();
            } else program.key(keyCode, modifiers);
            return true;
        }
        if (disc.cardOpen() && !busy() && !shell.popoverOpen() && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) {
            disc.play();
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE && closingAt < 0) {
            if (disc.cardOpen()) {
                disc.closeCard();
                return true;
            }
            if (nc.open()) {
                nc.close();
                return true;
            }
            if (shell.popoverOpen()) {
                shell.closePopover();
                return true;
            }
            if (launchpad.visible()) {
                launchpad.close();
                return true;
            }
            if (widgets.editing()) {
                widgets.stopEditing();
                return true;
            }
            if (windows.back()) return true;
        }
        if (launchpad.visible() && !busy()) {
            launchpad.key(keyCode, modifiers);
            return true;
        }
        if (keyCode == InputConstants.KEY_F4 && !busy()) {
            launchpad.toggle();
            return true;
        }
        if (!busy() && !shell.popoverOpen()) {
            OsApp f = front();
            if (f != null && f.key(keyCode, modifiers)) return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (program != null) {
            program.keyUp(keyCode);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (busy() || program != null) return true;
        if (lock.locked()) {
            lock.typed(c);
            return true;
        }
        if (launchpad.visible()) return launchpad.typed(c);
        if (widgets.editing()) return true;
        OsApp f = front();
        return f != null && f.typed(c) || super.charTyped(c, modifiers);
    }

    @Override
    public void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null
                || mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 36
                || !(mc.level.getBlockState(pos).getBlock() instanceof ComputerBlock)) {
            onClose();
            return;
        }
        ComputerBlockEntity be = computer();
        if (be != null && !Profile.guest()) Desk.use(be.number());           // номер новому компьютеру выдаёт сервер
    }

    @Override
    public void removed() {
        // ушли от компьютера (Esc, отошли, открыли другое окно) — он выключается, как по кнопке «Выключить»
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.getConnection() != null && mc.level.getBlockState(pos).getBlock() instanceof ComputerBlock) {
            if (closingAt < 0) {
                if (!MusicPlayer.phone) MusicPlayer.stop();      // музыка с телефона играет дальше
                PacketDistributor.sendToServer(new ModNetwork.Power(pos, false));
            }
            com.retrotech.client.ComputerRenderer.powerOff(pos);
        }
        closeProgram();
        music.dispose();
        tube.dispose();
        notes.closed();
        calendar.closed();
        com.retrotech.client.puzzle.PuzzleStore.saveAll();
        com.retrotech.client.english.Progress.flush();
        jigsaw.closed();
        CameraAnim.close();
        MonitorView.hide();
        grabbed(false);
        setCursorHidden(false);
        windows.releaseAll();
        Profile.guest(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
