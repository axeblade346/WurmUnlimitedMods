package gmexec;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.PreInitable;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

/** GM exec - by Axeblade: exec files of GM # commands, one line at a time, on the home test server only. */
public class GmExecMod implements WurmClientMod, Configurable, PreInitable, Initable {
    @Override
    public void configure(java.util.Properties p) { GmExec.configure(p); }

    @Override
    public void preInit() {
        ClassPool pool = HookManager.getInstance().getClassPool();
        try {
            CtClass hud = pool.get("com.wurmonline.client.renderer.gui.HeadsUpDisplay");
            hud.getDeclaredMethod("init").insertAfter("gmexec.GmExec.hudReady(this);");
            hud.getDeclaredMethod("gameTick").insertAfter("gmexec.GmExec.tick();");
            for (CtMethod m : hud.getDeclaredMethods("textMessage")) {
                if (m.getParameterTypes()[1].getName().equals("float")) m.insertBefore("gmexec.GmExec.text($1, $5);");
                else m.insertBefore("{ StringBuilder b = new StringBuilder(); java.util.Iterator i = $2.iterator();"
                        + " while (i.hasNext()) b.append(((com.wurmonline.shared.util.MulticolorLineSegment) i.next()).getText());"
                        + " gmexec.GmExec.text($1, b.toString()); }");
            }
            CtClass scl = pool.get("com.wurmonline.client.comm.ServerConnectionListenerClass");
            scl.getDeclaredMethod("reconnect").insertBefore("gmexec.GmExec.reconnected();");
            GmExec.log("hooks : ok");
        } catch (Throwable e) { GmExec.log("hooks FAILED : " + e); }
    }

    @Override
    public void init() {
        try {
            ModConsole.addConsoleListener(new ConsoleListener() {
                @Override public boolean handleInput(String line, Boolean silent) { return GmExec.console(line); }
            });
        } catch (Throwable e) { GmExec.log("console registration FAILED : " + e); }
    }
}
