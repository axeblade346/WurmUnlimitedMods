package axeblade.wurm.caveheights;

import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

import com.wurmonline.client.game.CaveDataBuffer;
import com.wurmonline.client.game.World;
import com.wurmonline.client.renderer.PickData;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;

/**
 * Cave Heights: adds the four corner heights, the height above the floor and the border slopes of a cave ceiling
 * to its mouse-over text. The game keeps these heights for drawing the cave but never shows
 * them. Read-only: nothing is sent to the server.
 */
public class CaveHeightsMod implements WurmClientMod, PreInitable, Initable, Configurable, ConsoleListener {

	static final String VERSION = "1.0.1";
	static final String NAME = "Cave Heights ( V#: " + VERSION + " )";
	private static final Logger logger = Logger.getLogger(CaveHeightsMod.class.getName());

	/** CaveWallPicker wall side of a ceiling */
	private static final int CEILING = 1;
	/** CaveDataBuffer returns this outside the area it has data for */
	private static final int NO_DATA = -100;

	private static boolean enabled = true;
	private static HeadsUpDisplay hud;
	private static boolean errorShown = false;

	@Override
	public void configure(Properties p) {
		enabled = !"false".equalsIgnoreCase(p.getProperty("enabled", "true").trim());
		logger.info(NAME + " : " + (enabled ? "on" : "off"));
	}

	@Override
	public void preInit() {
		try {
			javassist.ClassPool pool = HookManager.getInstance().getClassPool();
			javassist.CtClass picker = pool.get("com.wurmonline.client.renderer.cave.CaveWallPicker");
			picker.getDeclaredMethod("getHoverDescription").insertAfter(
					"axeblade.wurm.caveheights.CaveHeightsMod.describe($1, world, x, y, wallSide);");
		} catch (Throwable t) {
			logger.log(Level.SEVERE, NAME + " : could not hook the cave mouse-over", t);
		}
	}

	@Override
	public void init() {
		HookManager.getInstance().registerHook("com.wurmonline.client.renderer.gui.HeadsUpDisplay", "init", "(II)V",
				() -> (proxy, method, args) -> {
					Object r = method.invoke(proxy, args);
					hud = (HeadsUpDisplay) proxy;
					return r;
				});
		ModConsole.addConsoleListener(this);
	}

	/** called from CaveWallPicker.getHoverDescription after the game's own text */
	public static void describe(PickData pd, World world, int x, int y, int side) {
		if (!enabled || pd == null || world == null) return;
		try {
			CaveDataBuffer cb = world.getCaveBuffer();
			if (cb == null) return;
			if (side != CEILING) return;
			// corners: NW = (x,y), NE = (x+1,y), SW = (x,y+1), SE = (x+1,y+1)
			int[] f = { cb.getRawFloor(x, y), cb.getRawFloor(x + 1, y), cb.getRawFloor(x, y + 1), cb.getRawFloor(x + 1, y + 1) };
			int[] c = { cb.getRawCeiling(x, y), cb.getRawCeiling(x + 1, y), cb.getRawCeiling(x, y + 1), cb.getRawCeiling(x + 1, y + 1) };
			for (int i = 0; i < 4; i++) if (f[i] == NO_DATA || c[i] == NO_DATA) return;
			pd.addText("Ceiling corners : NW " + c[0] + "   NE " + c[1]);
			pd.addText("Ceiling corners : SW " + c[2] + "   SE " + c[3]);
			pd.addText("From floor : NW " + (c[0] - f[0]) + "   NE " + (c[1] - f[1]));
			pd.addText("From floor : SW " + (c[2] - f[2]) + "   SE " + (c[3] - f[3]));
			pd.addText("Ceiling slopes : " + slopes(c));
		} catch (Throwable t) {
			if (!errorShown) {
				errorShown = true;
				logger.log(Level.WARNING, NAME + " : " + t, t);
				console("stopped working : " + t + ". Please send this line to Axeblade.");
			}
		}
	}

	/** border slopes N, E, S, W as the height difference between the border's two corners */
	private static String slopes(int[] h) {
		int n = Math.abs(h[1] - h[0]), e = Math.abs(h[3] - h[1]), s = Math.abs(h[3] - h[2]), w = Math.abs(h[2] - h[0]);
		if (n == 0 && e == 0 && s == 0 && w == 0) return "flat";
		return "N " + n + "   E " + e + "   S " + s + "   W " + w;
	}

	private static void console(String s) {
		if (hud != null) hud.consoleOutput(NAME + " : " + s);
	}

	@Override
	public boolean handleInput(String string, Boolean silent) {
		if (string == null) return false;
		String[] a = string.trim().split("\\s+");
		if (a.length == 0 || !"caveheights".equalsIgnoreCase(a[0])) return false;
		String cmd = a.length > 1 ? a[1].toLowerCase() : "";
		if ("on".equals(cmd)) enabled = true;
		else if ("off".equals(cmd)) enabled = false;
		console((enabled ? "on" : "off") + ". Commands : caveheights on|off");
		return true;
	}

	@Override
	public String getVersion() {
		return VERSION;
	}
}
