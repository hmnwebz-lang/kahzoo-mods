# Kahzoo's Mini Client 0.1.0 (early stage, NOT production ready)

## Status
- Backend: written, automated two-account test run (Mojang check replaced by a stub). Not tested against real Mojang or deployed.
- Mod (both versions): K opens/closes a dark/purple menu, logo header, six tabs. NEVER COMPILED OR RUN.
- Not built: tab contents, badge next to names, mod-to-backend connection, Fullbright, waypoints and sharing,
  invisible-player particles, settings (themes, accent, scale, transparency, saving). Keybind is changeable in Minecraft Controls.

## Get the JARs
Upload this folder's contents to a new GitHub repository (include .github), open Actions, run "build",
and download the two artifacts. Use the jar without "-sources". If it fails, send the log back.

## Install
Install Fabric Loader and the matching Fabric API, then put the matching jar in .minecraft/mods.

## Backend (Node 22)
    cd backend && node --test test.js && node server.js
Deploy on any Node host behind HTTPS with a persistent disk; set PORT and DATA_FILE.
It stores messages unencrypted in one JSON file. Sessions reset on restart. Behind a proxy the rate limit is shared by everyone.

## Badge verification limit
The backend proves ownership of a Minecraft account. It cannot prove that the program logging in is this client:
someone with a real account could imitate it and get a badge.
