Reminders 1.0.0, by Axeblade (axeblade346)
A client mod for Wurm Unlimited : tells you when it is time to pray, to meditate and to cast.

WHAT IT DOES
A reminder is a text on the screen, a line in the Event tab and a bell.
  Prayer       20 minutes after your last prayer.
  Meditation   30 minutes after your last meditation.
  Cast         when your favor is full (or at a level you choose), and again only after you have spent some.
The times are saved for each character in mods/reminders/times, in real clock time. They keep counting while you are
logged out. When the time ran out while you were away, you are told once, about 10 seconds after you log in.
A second prayer or meditation too soon after the last one does not restart the time, because the server does not count it.
The first reminder for a character comes after its first prayer or meditation with this mod.

CONSOLE (F1)
  reminders                              shows the time left, your settings and the commands
  reminders on | off                     the whole mod
  reminders pray on | off | 20           the prayer reminder, or its minutes
  reminders meditate on | off | 30       the meditation reminder, or its minutes
  reminders cast on | off | full | 30 | 80%    the cast reminder, or its level
  reminders sound on | off               the bell
  reminders repeat off | 5               tell it again every 5 minutes until you have done it
  reminders test                         shows a reminder now
  reminders forget                       forgets the saved times of this character
Changes are saved in mods/reminders.properties.

SERVERS
Servers you reach through the same address (such as Sklotopolis' Infinity and Liberty) share a character's times. A
character with the same name on another address has its own.
The mod only reads what the game already shows. It never prays, meditates or casts for you.
