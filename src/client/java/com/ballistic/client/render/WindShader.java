package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.mojang.blaze3d.buffers.Std140Builder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL41C;
import static org.lwjgl.opengl.GL33C.*;

/** Add displacement to the existing terrain vertex stage, including the pack's shadow pass. */
public final class WindShader {
	private static final String[] PLANTS = {
		"wild_grass_blades", "tall_wild_grass_blades", "ruins/rushes", "meadow_plants", "ruins/tips",
		"oak_leaves_branches", "oak_leaves_sprays", "pine_needles_branches", "pine_needles_sprays"
	};
	private static final Map<Integer, Integer> programs = new HashMap<>();
	public static final int VECTORS = 4 + PLANTS.length;
	public static final int WIND_BYTES = VECTORS * 4 * Float.BYTES;
	private static final float[] data = new float[4 * VECTORS];
	private static final String FIELD = "vec4 bxWind[" + VECTORS + "];";
	private static final String SOURCE = readSource();
	private static final String LOOSE_SOURCE = "uniform " + FIELD + "\n" + SOURCE;
	private static Object atlasContents;
	private static boolean enabled;

	private WindShader() {}

	private static String readSource() {
		try (var stream = WindShader.class.getResourceAsStream("/ballistic_wind.glsl")) {
			return stream == null ? "" : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			return "";
		}
	}

	// Vanilla compiles the same source to SPIR-V for both Vulkan and OpenGL.
	public static String extendTerrainUniform(String source) {
		return source.replace("ivec2 TextureSize;", "ivec2 TextureSize;\n    " + FIELD + "\n#define BALLISTIC_WIND");
	}

	// Sodium 0.9 uses its own std140 block for both graphics backends.
	public static String extendSodiumUniform(String source) {
		return source.replace("bool u_UseRGSS;", "bool u_UseRGSS;\n    " + FIELD + "\n#define BALLISTIC_WIND");
	}

	public static String sodiumVertex(String source) {
		return bendVertex(source, "vec3 position = (_vert_position + translation) - u_CameraOffset;",
				"position", "_vert_tex_diffuse_coord");
	}

	public static String terrainVertex(String source) {
		return bendVertex(source, "vec3 pos = vertexData.position + (ChunkPosition - CameraBlockPos) + CameraOffset;",
				"pos", "vertexData.UV0");
	}

	private static String bendVertex(String source, String declaration, String position, String uv) {
		if (SOURCE.isEmpty() || !source.contains(declaration) || !source.contains("void main()")) return source;
		return source.replace("void main()", "#ifdef BALLISTIC_WIND\n" + SOURCE + "\n#endif\nvoid main()")
				.replace(declaration, declaration + "\n#ifdef BALLISTIC_WIND\n    " + position + " = bxBend("
						+ position + ", " + uv + ");\n#endif");
	}

	public static void writeTerrain(Std140Builder buffer) {
		for (int i = 0; i < data.length; i += 4) {
			buffer.putVec4(data[i], data[i + 1], data[i + 2], data[i + 3]);
		}
	}

	// Iris supplies its own copy of u_Globals and reconstructs the vertex for both
	// colour and shadow passes before compiling the pack for the selected backend.
	private static final String IRIS_POSITION =
			"(_vert_position + iris_RegionOffset + _get_draw_translation(_draw_id)) - u_CameraOffset";

	public static String irisTerrain(String source) {
		if (source == null || SOURCE.isEmpty() || !source.contains("uniform u_Globals")
				|| !source.contains("bool u_UseRGSS;") || source.contains("bxWind[")) return source;
		return bendIris(source.replace("bool u_UseRGSS;", "bool u_UseRGSS; " + FIELD), SOURCE);
	}

	private static String bendIris(String source, String code) {
		if (!source.contains("vec4 getVertexPosition()") || !source.contains(IRIS_POSITION)
				|| !source.contains("_vert_tex_diffuse_coord")) return source;
		return source.replace("vec4 getVertexPosition()", code + "\nvec4 getVertexPosition()")
				.replace(IRIS_POSITION, "bxBend(" + IRIS_POSITION + ", _vert_tex_diffuse_coord)");
	}

	// Fallback for older OpenGL renderers without the shared terrain buffer.
	public static String patch(String source) {
		if (SOURCE.isEmpty() || !source.contains("gl_Position") || source.contains("bxWind[")) return source;
		if (source.contains(IRIS_POSITION)) return bendIris(source, LOOSE_SOURCE);
		boolean sodium = source.contains("vec3 position = (_vert_position + translation) - ") && source.contains("_vert_tex_diffuse_coord");
		if (!sodium) return source;
		int main = source.indexOf("void main()");
		int start = source.indexOf("vec3 position = ", main);
		int end = source.indexOf(';', start);
		if (main < 0 || start < main || end < 0) return source;
		return source.substring(0, main) + LOOSE_SOURCE + "\n" + source.substring(main, end + 1)
				+ "\n    position = bxBend(position, _vert_tex_diffuse_coord);"
				+ source.substring(end + 1);
	}

	public static void register(int id) {
		int loc = glGetUniformLocation(id, "bxWind[0]");
		if (loc >= 0) programs.put(id, loc);
	}

	public static void remove(int id) {
		programs.remove(id);
	}

	static void disable() {
		if (!enabled) return;
		data[0] = 0;
		upload();
		enabled = false;
	}

	static void apply(Minecraft mc, WindField wind, Vec3 eye) {
		var atlas = mc.getAtlasManager().getAtlasOrThrow(QuadAtlas.BLOCK.getId());
		// Reload may repack the same atlas instance. Its sprites are replaced together.
		var first = atlas.getSprite(Ballistic.id("block/" + PLANTS[0]));
		if (first != atlasContents) {
			for (int i = 0; i < PLANTS.length; i++) {
				var sprite = atlas.getSprite(Ballistic.id("block/" + PLANTS[i]));
				int at = (4 + i) * 4;
				data[at] = sprite.getU(0);
				data[at + 1] = sprite.getV(0);
				data[at + 2] = sprite.getU(1);
				data[at + 3] = sprite.getV(1);
			}
			atlasContents = first;
		}
		data[0] = 1;
		data[1] = wind.dx();
		data[2] = wind.dz();
		data[3] = wind.base();
		data[4] = wind.front();
		data[5] = wind.ripple();
		data[6] = wind.flutter();
		double angle = mc.level.dimension().identifier().toString().hashCode() % 17;
		data[8] = (float)Math.cos(angle);
		data[9] = (float)Math.sin(angle);
		data[10] = (float)(eye.x % 256);
		data[11] = (float)(eye.z % 256);
		data[12] = (float)(eye.y % 256);
		upload();
		enabled = true;
	}

	private static void upload() {
		if (programs.isEmpty()) return;
		if (GL.getCapabilities().OpenGL41) {
			programs.forEach((id, location) -> GL41C.glProgramUniform4fv(id, location, data));
		} else {
			int old = glGetInteger(GL_CURRENT_PROGRAM);
			try {
				programs.forEach((id, location) -> {
					glUseProgram(id);
					glUniform4fv(location, data);
				});
			} finally {
				glUseProgram(old);
			}
		}
	}
}
