package dev.kragnoth.toomanybackports.client;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import dev.kragnoth.toomanybackports.command.PostEffects;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;

/** Draws the post effects /posteffect put on the player. */
public final class PostEffectRenderer {
    private static final FileToIdConverter FILES = FileToIdConverter.json("post_effect");

    private PostEffectRenderer() {
    }

    static Stream<Identifier> available() {
        return FILES.listMatchingResources(Minecraft.getInstance().getResourceManager()).keySet().stream().map(FILES::fileToId);
    }

    public static void render(GraphicsResourceAllocator resources) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        for (Identifier effect : PostEffects.of(minecraft.player)) {
            // Asking for one that doesn't exist makes the game turn off every resource pack.
            if (minecraft.getResourceManager().getResource(FILES.idToFile(effect)).isEmpty()) {
                continue;
            }
            var chain = minecraft.getShaderManager().getPostChain(effect, LevelTargetBundle.MAIN_TARGETS);
            if (chain != null) {
                chain.process(minecraft.getMainRenderTarget(), resources);
            }
        }
    }
}
