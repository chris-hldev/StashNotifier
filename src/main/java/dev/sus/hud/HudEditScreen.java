package dev.sus.hud;

import dev.sus.config.StashConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class HudEditScreen extends Screen {
	private final Screen parent;
	private boolean dragging;
	private double grabDx, grabDy;

	public HudEditScreen() {
		this(null);
	}

	public HudEditScreen(Screen parent) {
		super(Component.literal("Stash Tracker HUD"));
		this.parent = parent;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.fill(0, 0, width, height, 0x40000000);
		SackHud.draw(g, true);
		g.outline(SackHud.lastX - 1, SackHud.lastY - 1, SackHud.lastW + 2, SackHud.lastH + 2,
			dragging ? 0xFF55FF55 : 0xFFFFFFFF);
		g.centeredText(font, "Drag to Move · Scroll to Resize · Right-Click to Change Background · Esc to Save",
			width / 2, height - 20, 0xFFFFFFFF);
		StashConfig.Hud hud = StashConfig.get().hud;
		g.centeredText(font, String.format("Scale: %.2f  Background: %s", hud.scale, hud.backgroundStyle),
			width / 2, height - 10, 0xFFAAAAAA);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
	}

	private boolean overHud(double mx, double my) {
		return mx >= SackHud.lastX && mx <= SackHud.lastX + SackHud.lastW
			&& my >= SackHud.lastY && my <= SackHud.lastY + SackHud.lastH;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!overHud(event.x(), event.y())) return super.mouseClicked(event, doubleClick);
		if (event.button() == 1) {
			StashConfig cfg = StashConfig.get();
			cfg.hud.backgroundStyle = cfg.hud.backgroundStyle.next();
			return true;
		}
		dragging = true;
		grabDx = event.x() - SackHud.lastX;
		grabDy = event.y() - SackHud.lastY;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging) return super.mouseDragged(event, dx, dy);
		StashConfig cfg = StashConfig.get();
		cfg.hud.x = (int) Math.round(event.x() - grabDx);
		cfg.hud.y = (int) Math.round(event.y() - grabDy);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		StashConfig cfg = StashConfig.get();
		cfg.hud.scale = Math.round(Math.max(0.5f, Math.min(3f, cfg.hud.scale + (float) scrollY * 0.1f)) * 10f) / 10f;
		return true;
	}

	@Override
	public void onClose() {
		StashConfig.save();
		if (parent != null) minecraft.gui.setScreen(parent);
		else super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
