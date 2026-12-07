package com.damla.minifutbol;

import android.content.Context;
import android.opengl.Matrix;
import android.view.TextureView;
import android.widget.FrameLayout;

import com.google.android.filament.Engine;
import com.google.android.filament.MaterialInstance;
import com.google.android.filament.Renderer;
import com.google.android.filament.RenderableManager;
import com.google.android.filament.TransformManager;
import com.google.android.filament.View;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.gltfio.Animator;
import com.google.android.filament.gltfio.FilamentAsset;
import com.google.android.filament.utils.ModelViewer;
import com.google.android.filament.utils.Utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Draws animated Mixamo GLB players over the existing football pitch. */
public final class CharacterModelLayer extends FrameLayout {
    private final PlayerPane keeper;
    private final PlayerPane striker;

    public CharacterModelLayer(Context context, Game3DView.State state) {
        super(context);
        setClipChildren(false);
        setClipToPadding(false);
        Utils.INSTANCE.init();

        keeper = new PlayerPane(context, state, true);
        striker = new PlayerPane(context, state, false);
        addView(keeper, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(striker, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        state.useRealModels = true;
    }

    public void onResume() {
        keeper.start();
        striker.start();
    }

    public void onPause() {
        keeper.stop();
        striker.stop();
    }

    private static final class PlayerPane extends TextureView implements Runnable {
        private final Game3DView.State state;
        private final boolean isKeeper;
        private final float[] unitTransform = new float[16];
        private final float[] worldTransform = new float[16];
        private final float[] finalTransform = new float[16];
        private ModelViewer viewer;
        private String loadedPath;
        private int appliedTeam = -1;
        private boolean running;

        PlayerPane(Context context, Game3DView.State state, boolean isKeeper) {
            super(context);
            this.state = state;
            this.isKeeper = isKeeper;
            setOpaque(false);
            setFocusable(false);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            try {
                viewer = new ModelViewer(this, Engine.create(),
                        new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
                viewer.setCameraFocalLength(24.0f);
                viewer.getView().setBlendMode(View.BlendMode.TRANSLUCENT);

                Renderer.ClearOptions clear = new Renderer.ClearOptions();
                clear.clear = true;
                clear.clearColor = new float[]{0.0f, 0.0f, 0.0f, 0.0f};
                viewer.getRenderer().setClearOptions(clear);

                loadModel(modelPath());
                running = true;
                post(this);
            } catch (Exception e) {
                state.useRealModels = false;
            }
        }

        @Override protected void onDetachedFromWindow() {
            running = false;
            removeCallbacks(this);
            // ModelViewer owns and releases its Filament resources when this view detaches.
            viewer = null;
            super.onDetachedFromWindow();
        }

        void start() {
            if (viewer != null && !running) {
                running = true;
                post(this);
            }
        }

        void stop() {
            running = false;
            removeCallbacks(this);
        }

        @Override public void run() {
            if (!running || viewer == null) return;
            try {
                String wanted = modelPath();
                if (!wanted.equals(loadedPath)) loadModel(wanted);
                applyTeamKit();
                updateCameraAndPosition();
                updateAnimation();
                viewer.render(System.nanoTime());
            } catch (Exception e) {
                state.useRealModels = false;
            }
            if (running) postDelayed(this, 33);
        }

        private String modelPath() {
            if (!isKeeper) return "characters_glb/Soccer Penalty Kick.glb";
            return "characters_glb/" + (state.keeperDive < 0f ? "kaleci_sol.glb" : "kaleci_sag.glb");
        }

        private void loadModel(String path) throws IOException {
            byte[] bytes;
            try (InputStream in = getContext().getAssets().open(path);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[16 * 1024];
                int count;
                while ((count = in.read(chunk)) != -1) out.write(chunk, 0, count);
                bytes = out.toByteArray();
            }
            ByteBuffer data = ByteBuffer.allocateDirect(bytes.length);
            data.put(bytes).flip();
            viewer.loadModelGlb(data);
            viewer.transformToUnitCube();
            loadedPath = path;
            appliedTeam = -1;

            FilamentAsset asset = viewer.getAsset();
            if (asset != null) {
                TransformManager transforms = viewer.getEngine().getTransformManager();
                transforms.getTransform(transforms.getInstance(asset.getRoot()), unitTransform);
            }
        }

        private void updateCameraAndPosition() {
            viewer.getCamera().lookAt(0.0, 5.5, 13.4, 0.0, 1.0, 0.0, 0.0, 1.0, 0.0);
            FilamentAsset asset = viewer.getAsset();
            if (asset == null) return;

            float x, y, z, yaw;
            if (isKeeper) {
                float dive = state.shooting ? clamp((state.progress - .18f) / .34f, 0f, 1f)
                        : (state.waiting ? 1f : 0f);
                x = state.keeperX;
                y = 1f - .18f * dive;
                z = -2.55f + 4f;
                yaw = 0f;
            } else {
                float phase = state.shooting || state.waiting ? state.progress : 0f;
                float runUp = clamp(phase / .22f, 0f, 1f);
                runUp = runUp * runUp * (3f - 2f * runUp);
                x = 0f;
                y = 1f;
                z = 5.85f - .78f * runUp + 4f;
                yaw = 180f;
            }

            Matrix.setIdentityM(worldTransform, 0);
            Matrix.translateM(worldTransform, 0, x, y, z);
            Matrix.rotateM(worldTransform, 0, yaw, 0f, 1f, 0f);
            Matrix.multiplyMM(finalTransform, 0, worldTransform, 0, unitTransform, 0);

            TransformManager transforms = viewer.getEngine().getTransformManager();
            transforms.setTransform(transforms.getInstance(asset.getRoot()), finalTransform);
        }

        private void updateAnimation() {
            Animator animator = viewer.getAnimator();
            if (animator == null || animator.getAnimationCount() == 0) return;
            float duration = animator.getAnimationDuration(0);
            float t;
            if (isKeeper) {
                t = state.shooting ? clamp((state.progress - .18f) / .42f, 0f, 1f)
                        : (state.waiting ? 1f : 0f);
            } else {
                t = state.shooting || state.waiting ? clamp(state.progress, 0f, 1f) : 0f;
            }
            animator.applyAnimation(0, duration * t);
            animator.updateBoneMatrices();
        }

        private void applyTeamKit() {
            int teamIndex = teamIndexForThisPlayer();
            if (teamIndex == appliedTeam) return;
            FilamentAsset asset = viewer.getAsset();
            if (asset == null) return;

            Game3DView.Team team = Game3DView.TEAMS[teamIndex];
            float[] shirt = linearColor(team.primary);
            float[] shorts = linearColor(team.secondary);
            RenderableManager renderables = viewer.getEngine().getRenderableManager();
            for (int entity : asset.getEntities()) {
                if (!renderables.hasComponent(entity)) continue;
                String name = asset.getName(entity);
                float[] color = name != null && name.contains("Ch23_Shirt") ? shirt
                        : (name != null && name.contains("Ch23_Pants") ? shorts : null);
                if (color == null) continue;

                int instance = renderables.getInstance(entity);
                int primitiveCount = renderables.getPrimitiveCount(instance);
                for (int i = 0; i < primitiveCount; i++) {
                    MaterialInstance material = renderables.getMaterialInstanceAt(instance, i);
                    material.setParameter("baseColorFactor", color[0], color[1], color[2], 1f);
                }
            }
            appliedTeam = teamIndex;
        }

        private int teamIndexForThisPlayer() {
            boolean homeAttacks = state.playerTurn || state.mode == Game3DView.State.MODE_TRAINING;
            if (isKeeper) return homeAttacks ? state.opponent : state.selected;
            return homeAttacks ? state.selected : state.opponent;
        }

        private static float[] linearColor(int argb) {
            return new float[]{linear((argb >> 16) & 255), linear((argb >> 8) & 255), linear(argb & 255)};
        }

        private static float linear(int channel) {
            float srgb = channel / 255f;
            return srgb <= .04045f ? srgb / 12.92f : (float) Math.pow((srgb + .055f) / 1.055f, 2.4);
        }

        private static float clamp(float value, float min, float max) {
            return Math.max(min, Math.min(max, value));
        }
    }
}
