package modprofiles;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.Versioned;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;

import javassist.ClassPool;
import javassist.CtClass;

/**
 * Mod Profiles: one set of enabled mods per player.
 *
 * An add-on to "Mod Manager" by Spike (mods\ModManagerMod), which it needs: see SpikeAddon for what comes
 * from Spike's mod. Choose a player in the launcher and the mods saved for that player are switched on and off
 * ([Spike] with Mod Manager's own switching). Mods are loaded when the game starts, so when the set differs from
 * what is loaded now, the launcher offers to restart ([Spike] Mod Manager's restart), and picks the same player
 * again after the restart. The ticks, userpacks, settings and window layouts are in Mod Manager's window.
 *
 * Profiles: mods\modprofiles\players\<player>.properties   (mod name = true / false)
 */
public class ModProfilesMod implements WurmClientMod, Initable, Versioned {
    static final Logger LOG = Logger.getLogger("ModProfiles");

    public ModProfilesMod() {
        ReleaseFile.watch();                    // before SkloGraphics looks for an update (in its init)
    }

    @Override
    public void init() {
        Profiles.startup();
        try {
            ClassPool cp = HookManager.getInstance().getClassPool();
            CtClass sb = cp.get("com.wurmonline.client.startup.ServerBrowserFX");
            sb.getDeclaredMethod("initialize").insertAfter("{ modprofiles.Profiles.onLauncher($0); }");
            sb.getDeclaredMethod("triggerChangeProfile").insertAfter("{ modprofiles.Profiles.onPlayer($1); }");
            // server list: show "ip:port - name", so the address can be copied into Launch_Players.txt
            try {
                CtClass ss = cp.get("com.wurmonline.client.steam.SteamServerFX");
                ss.getDeclaredMethod("getServerName").insertAfter(
                        "{ if ($_ != null && ipAddressString != null && !$_.startsWith(ipAddressString)) $_ = ipAddressString + \":\" + (port & 0xFFFF) + \" - \" + $_; }");
                LOG.info("[ModProfiles] server addresses shown in the server list");
            } catch (Throwable t) {
                LOG.log(Level.WARNING, "[ModProfiles] could not add the addresses to the server list", t);
            }
            // userpacks per player: the game reads WurmLauncher\\userpacks when Connect is pressed
            try {
                CtClass res = cp.get("com.wurmonline.client.resources.Resources");
                res.getDeclaredMethod("loadUserPacks").insertBefore("{ if (!modprofiles.Profiles.userPacksAllowed()) return 0; }");
                LOG.info("[ModProfiles] userpacks can be switched off per player");
            } catch (javassist.NotFoundException nf) {
                LOG.info("[ModProfiles] this client has no userpacks (not the beta branch)");
            }
            // [Spike] Mod Profiles' part of Mod Manager's window, and his switching and restart
            try {
                SpikeAddon.hook(cp);
            } catch (Throwable t) {
                LOG.log(Level.SEVERE, "[ModProfiles] could not add to Spike's Mod Manager (is mods\\ModManagerMod installed?)", t);
            }
            LOG.info("[ModProfiles] hooked the launcher's player choice");
        } catch (Throwable e) {
            LOG.log(Level.SEVERE, "[ModProfiles] could not hook the launcher", e);
        }
    }

    @Override
    public String getVersion() {
        return "2.1";
    }
}
