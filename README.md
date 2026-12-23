# NotBot

NotBot shows you who is joining your Minecraft server and helps keep bots out. Made by Pumpkani for Byte Labs, because gianni's antibot was bad!

When a player joins, anyone with notbot.admin gets a short message in chat with a [View join overview] button. Clicking it opens a menu with their IP, ping, client, playtime, alt accounts and a risk score. You can kick, ban or IP ban them from the same menu.

It works on Paper and forks like Purpur, from 1.21 to 26.4. Spigot isn't supported. On 1.21.9 and newer you get dialog menus with item sprites. 1.21.7 and 1.21.8 have the same menus without sprites in the text, and older versions use chest menus.

## Installing

Put the jar in your plugins folder and restart the server. Then run /notbot and open Settings. If you want locations and VPN detection, turn on Network lookup there. It's off by default because it sends player IPs to proxycheck.io.

## Commands

You can use /nb, /notbot or /antibot. On its own it opens the dashboard.

/nb check <player> - open a player's join overview

/nb recent - see who joined lately

/nb suspects - online players, riskiest first

/nb alts <player> - accounts that share an IP

/nb ip <address> - accounts on an IP

/nb kick <player> [reason]

/nb ban <player> [length] [reason]

/nb ipban <player or ip> [length] [reason]

/nb unban <player or ip>
  
/nb trust <player> - skip all checks for a player

/nb untrust <player>
  
/nb verify <player> - freeze a player until they pass a human check

/nb purge [time] - remove online players who first joined recently

/nb lockdown [on, off or time] - only let known players join

/nb log - recent blocks, bans and attacks

/nb alerts - turn your own join messages on or off

/nb settings

/nb reload

/nb about

/nb help


Lengths look like 30m, 12h or 7d. Leave it out for a permanent ban.

## Permissions

notbot.admin gives access to everything and is given to ops by default. notbot.bypass lets a player skip human checks and risk kicks.

## How it stops bots

If more than 12 new players try to join within 10 seconds, flood protection turns on. New players then have to refresh their multiplayer list, rejoin, and click the right item to prove they're human. Players who already play on your server can join as normal. You can change these numbers in the config.

There is also a limit on accounts per IP and on how often someone can retry. The human check stops basic bots, but someone could write one that solves it, so don't rely on it alone.

## Config

The main options are in /nb settings and the rest are in config.yml. Kick messages are in messages.yml.

If you use Velocity or BungeeCord, turn on IP forwarding, otherwise everyone will look like they have the same IP.

NotBot saves names, UUIDs, IPs and playtime in plugins/NotBot/notbot.db.

## Building

Run ./gradlew build with Java 21. The jar will be in build/libs.

## Contact

Discord: @pumpkani
Byte Labs: https://discord.gg/FM3c7VHfGw

Licensed under MIT.
