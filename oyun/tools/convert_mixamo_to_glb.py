"""Convert the three Mixamo FBX files used by Penaltı Kralları to animated GLB.

Run with Blender's bundled Python, for example:
  blender -b --python tools/convert_mixamo_to_glb.py -- \
    "C:/AndroidProjects/oyun/app/src/main/assets/characters" \
    "C:/AndroidProjects/oyun/app/src/main/assets/characters_glb"

Each FBX is imported into a clean scene and exported separately, preserving
its armature, skin, materials, and animation for a runtime glTF renderer.
"""

from pathlib import Path
import sys

FILES = (
    "Soccer Penalty Kick.fbx",
    "kaleci_sag.fbx",
    "kaleci_sol.fbx",
)


def args_after_separator():
    try:
        args = sys.argv[sys.argv.index("--") + 1 :]
    except ValueError:
        args = []
    if len(args) != 2:
        raise SystemExit(
            "Usage: blender -b --python tools/convert_mixamo_to_glb.py -- "
            "<fbx-folder> <output-folder>"
        )
    return Path(args[0]), Path(args[1])


def clear_scene(bpy):
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete(use_global=False)
    for block in bpy.data.collections:
        if block.name != "Collection":
            bpy.data.collections.remove(block)


def split_kit_materials(bpy):
    """Give shirt and shorts their own plain white, tintable material slots."""
    for object_name in ("Ch23_Shirt", "Ch23_Pants"):
        obj = bpy.data.objects.get(object_name)
        if obj is None or obj.type != "MESH" or not obj.data.materials:
            print(f"Warning: could not find separate kit mesh {object_name}")
            continue
        material = obj.data.materials[0].copy()
        material.name = object_name + "_Kit"
        material.use_nodes = True
        nodes = material.node_tree.nodes
        links = material.node_tree.links
        shader = next((node for node in nodes if node.type == "BSDF_PRINCIPLED"), None)
        if shader is not None:
            base_color = shader.inputs.get("Base Color")
            if base_color is not None:
                for link in list(links):
                    if link.to_node == shader and link.to_socket == base_color:
                        links.remove(link)
                base_color.default_value = (1.0, 1.0, 1.0, 1.0)
            metallic = shader.inputs.get("Metallic")
            roughness = shader.inputs.get("Roughness")
            if metallic is not None:
                metallic.default_value = 0.0
            if roughness is not None:
                roughness.default_value = 0.78
        obj.data.materials[0] = material


def main():
    import bpy

    source, output = args_after_separator()
    output.mkdir(parents=True, exist_ok=True)
    missing = [name for name in FILES if not (source / name).is_file()]
    if missing:
        raise SystemExit("FBX file(s) not found: " + ", ".join(missing))

    for filename in FILES:
        clear_scene(bpy)
        source_file = source / filename
        target_file = output / (source_file.stem + ".glb")
        bpy.ops.import_scene.fbx(filepath=str(source_file), use_anim=True)
        split_kit_materials(bpy)

        # Mixamo character textures can be very large PNGs. Cap them at 1024px
        # for a mobile-friendly GLB while retaining the embedded skin textures.
        for image in bpy.data.images:
            if image.source != "FILE" or not image.size[0] or not image.size[1]:
                continue
            width, height = image.size
            longest = max(width, height)
            if longest > 1024:
                scale = 1024.0 / longest
                image.scale(max(1, round(width * scale)), max(1, round(height * scale)))

        # Export the imported mesh, armature, materials, and available action.
        bpy.ops.object.select_all(action="SELECT")
        bpy.ops.export_scene.gltf(
            filepath=str(target_file),
            export_format="GLB",
            export_animations=True,
            export_skins=True,
            export_materials="EXPORT",
            export_image_format="JPEG",
            export_image_quality=82,
        )
        print(f"Converted {source_file.name} -> {target_file}")


if __name__ == "__main__":
    main()
