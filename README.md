# Kill Effect

Client-side visual effects for Minecraft Java Edition 1.21.11 with Fabric and Java 21. Choose the Russian or English JAR from the release and put it with Fabric API in the instance's `mods` folder. Add Mod Menu to open the settings screen.

## Effects

- **Lightning** draws a branching white-blue discharge with an impact flash and a one-second default duration.
- **Devil Hand** animates an articulated hand emerging from a red portal, gripping the waist of a struggling player copy and yanking it below the floor. Default duration is three seconds.
- **UFO** lowers an animated tractor beam from a rotating metal saucer over a braced player copy. The hands release in sequence, the body enters the green hatch, and the ship banks away. Default duration is four seconds.
- **Heavenly Beam** draws a thin blue column with a white contact glow for two seconds by default.
- **Shatter** cuts the posed model into textured pieces. Each rebounds and slides against local block collision shapes. A shared budget caps the scene at 120 fragments.
- **Ballistic Missile**, **Shahed** and **Atomic Bomb** are miniature cinematic flybys. The drone has a moving motor sound. The aircraft opens its bay before releasing the load. The atomic flash has an independent brightness control.
- **Mace Effects** draws a connected wind front with embedded streaks. It widens towards 1.6 blocks across the ground over a default radius of 20 blocks and stays one pixel high. A separate optional dent uses the attack-time intersection with the animated head, stores it in head coordinates and deforms that side after a confirmed local mace hit. Six preview directions are available.
- **Camera Effects** provides independent shake and soft motion on confirmed mace smashes. The two options start disabled and affect the rendered view.

Select one kill effect or enable random mode and choose the effects in its pool. Each effect has its own color, animation settings and smoothing. Kill, wind, dent and camera settings accept individual start delays from zero to 60 seconds (e.g. `150 ms` or `1,5 с`). Open the settings while in a world to play a preview with a visual copy of your skin. The mod uses the client-visible damage source and a death notification or health update. Attribution can miss events when a server rewrites or omits those data. The moving copies use player skin and skin layers. Shatter also supports mobs with visible cube-based living models.

## Replay Capture

Turn Replay Capture on in Mod Menu. It starts in a world and saves the previous 30 seconds by default with **F8**. The key can also be changed in Minecraft Controls. Choose a duration up to 1,800 seconds, resolution, frame rate, quality, bitrate and output folder. A native-resolution change or changes to the active recording configuration start a fresh buffer.

Install an [FFmpeg build](https://ffmpeg.org/download.html) with libx264, or a compatible hardware H.264 encoder. Put the binary on PATH or set its path in Replay Capture. The mod tests the available hardware encoders and falls back to libx264. It captures the composed game frame, including Kill Effect visuals, and maintains a disk buffer of compressed one-second segments. MP4 export runs in the background. Clips start on a segment keyframe, so they can be up to a second shorter than the configured duration. The default save directory is `replays` inside the Minecraft instance.

Game audio is opt-in. Route Minecraft audio to a loopback device and select the corresponding FFmpeg input. Use the PulseAudio monitor name on Linux, a DirectShow loopback such as Stereo Mix on Windows, or a virtual AVFoundation audio input on macOS. A shared system-output monitor also records other applications routed to it. Video continues when the selected audio input is unavailable.

## Build

Run `gradle build` with Gradle 9.2.1 and Java 21. The two installable JARs appear in `build/editions/`. Install one edition at a time. Both contain the same client code and share the same settings file.
