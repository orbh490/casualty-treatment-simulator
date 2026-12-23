package game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import com.jme3.light.Light;
import com.jme3.math.ColorRGBA;
import com.jme3.post.SceneProcessor;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

/**
 * מה שהיה בסצנה לפני בניית הזירה. restore מוחק את כל מה שנוסף מאז, בלי שכל רכיב
 * יצטרך לזכור מה הוא הוסיף.
 */
final class SceneSnapshot {

	private final Node rootNode, guiNode;
	private final ViewPort viewPort;
	private final Set<Spatial> scene, gui;
	private final Set<Light> lights = new HashSet<>();
	private final Set<SceneProcessor> processors;
	private final ColorRGBA background;
	private final ShadowMode shadowMode;

	SceneSnapshot(Node rootNode, Node guiNode, ViewPort viewPort) {
		this.rootNode = rootNode;
		this.guiNode = guiNode;
		this.viewPort = viewPort;
		scene = new HashSet<>(rootNode.getChildren());
		gui = new HashSet<>(guiNode.getChildren());
		rootNode.getLocalLightList().forEach(lights::add);
		processors = new HashSet<>(viewPort.getProcessors());
		background = viewPort.getBackgroundColor().clone();
		shadowMode = rootNode.getShadowMode();
	}

	void restore() {
		detachNew(rootNode, scene);
		detachNew(guiNode, gui);
		for (Light l : rootNode.getLocalLightList().clone()) {
			if (!lights.contains(l)) {
				rootNode.removeLight(l);
			}
		}
		for (SceneProcessor p : new ArrayList<>(viewPort.getProcessors())) {
			if (!processors.contains(p)) {
				viewPort.removeProcessor(p);
			}
		}
		viewPort.setBackgroundColor(background);
		rootNode.setShadowMode(shadowMode);
	}

	private static void detachNew(Node node, Set<Spatial> before) {
		for (Spatial s : new ArrayList<>(node.getChildren())) {
			if (!before.contains(s)) {
				s.removeFromParent();
			}
		}
	}
}
