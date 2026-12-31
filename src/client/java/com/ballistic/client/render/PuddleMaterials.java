package com.ballistic.client.render;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.level.block.Blocks;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Optional Iris/Sodium support. The ground and the water film share a block state. */
public final class PuddleMaterials {
	private static final int WATER = 0x42570000;
	private static volatile Bridge active;

	private PuddleMaterials() {}

	// Only enable the shader mesh once the optional bufferQuad injection actually runs.
	static int tag() {
		Bridge bridge = active;
		if (bridge == null) return 0;
		try {
			if (!(boolean) bridge.packActive.invokeExact()) return 0;
			var ids = (Object2IntMap<?>) bridge.ids.invokeExact();
			if (ids == null) return 0;
			int id = ids.getOrDefault(Blocks.WATER.defaultBlockState(), -1);
			return id >= 0 && id <= 0xffff ? WATER | id : 0;
		} catch (Throwable failure) {
			disable(failure);
			return 0;
		}
	}

	public static void encode(Object renderer, Object quad) {
		Bridge bridge = Holder.BRIDGE;
		if (bridge == null || active == null) return;
		try {
			int tag = (int) bridge.tag.invokeExact(quad);
			if ((tag & 0xffff0000) != WATER) return;
			// Never change the renderer's current block ID. Iris rewrites these scratch
			// vertices on the next quad, including props and the dry road underneath.
			for (Object v : (Object[]) bridge.vertices.invokeExact(renderer)) {
				bridge.write.invoke(v, (byte) 0, (byte) 1, tag & 0xffff,
						(int) bridge.x.invoke(v), (int) bridge.y.invoke(v), (int) bridge.z.invoke(v));
			}
		} catch (Throwable failure) {
			disable(failure);
		}
	}

	private static void disable(Throwable failure) {
		active = null;
		if (failure instanceof Error error && !(error instanceof LinkageError)) throw error;
		System.getLogger("ballistic").log(System.Logger.Level.WARNING, "Disabling Iris puddle materials", failure);
	}

	private static final class Holder {
		static final Bridge BRIDGE = active = Bridge.bind();
	}

	private record Bridge(MethodHandle packActive, MethodHandle ids, MethodHandle tag, MethodHandle vertices, MethodHandle write,
			MethodHandle x, MethodHandle y, MethodHandle z) {
		static Bridge bind() {
			try {
				var lookup = MethodHandles.lookup();
				var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				var settings = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
				var vertex = Class.forName("net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension");
				String sodium = "net.caffeinemc.mods.sodium.client.render.";
				var renderer = Class.forName(sodium + "chunk.compile.pipeline.BlockRenderer");
				var quad = Class.forName(sodium + "model.QuadViewImpl");
				var vertices = renderer.getDeclaredField("vertices");
				if (!vertex.isAssignableFrom(vertices.getType().getComponentType())) return null;
				return new Bridge(
						lookup.unreflect(api.getMethod("isShaderPackInUse")).bindTo(api.getMethod("getInstance").invoke(null)),
						lookup.unreflect(settings.getMethod("getBlockStateIds")).bindTo(settings.getField("INSTANCE").get(null)),
						lookup.unreflect(quad.getMethod("getTag")).asType(MethodType.methodType(int.class, Object.class)),
						MethodHandles.privateLookupIn(renderer, lookup).unreflectGetter(vertices)
								.asType(MethodType.methodType(Object[].class, Object.class)),
						lookup.unreflect(vertex.getMethod("iris$setData", byte.class, byte.class, int.class, int.class, int.class, int.class)),
						lookup.unreflect(vertex.getMethod("getLocalPosX")),
						lookup.unreflect(vertex.getMethod("getLocalPosY")),
						lookup.unreflect(vertex.getMethod("getLocalPosZ")));
			} catch (ReflectiveOperationException | LinkageError | RuntimeException unsupported) {
				return null;
			}
		}
	}
}
