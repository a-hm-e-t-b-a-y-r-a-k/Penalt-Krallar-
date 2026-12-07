# Mixamo character conversion

The Android renderer cannot load FBX directly. Convert the three Mixamo FBX
files to GLB with Blender before adding them to the app. The conversion keeps
the character skin and animation; the game still needs a GLB runtime renderer
to display and play those animations. The shirt and shorts get separate white
materials so Android can tint them with the selected team's primary and
secondary colors at runtime.

1. Install Blender from [blender.org/download](https://www.blender.org/download/).
2. Open PowerShell and run (adjust the Blender executable path if needed):

```powershell
& "C:\Program Files\Blender Foundation\Blender 5.2\blender.exe" -b --python "C:\AndroidProjects\oyun\tools\convert_mixamo_to_glb.py" -- "C:\AndroidProjects\oyun\source-models" "C:\AndroidProjects\oyun\converted-models"
```

The output folder is intentionally outside `src/main/assets`, so the large
source FBX/converted files are not accidentally packaged into the APK. Once
converted, only optimized runtime GLB files should be copied into the app.
