package net.nextbotchase.client.config;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** A slider for a number between min and max, snapped to a step. */
public class RangeSlider extends AbstractSliderButton {
	private final double min;
	private final double max;
	private final double step;
	private final DoubleFunction<Component> label;
	private final DoubleConsumer onChange;

	public RangeSlider(int x, int y, int width, int height, double min, double max, double step, double value,
			DoubleFunction<Component> label, DoubleConsumer onChange) {
		super(x, y, width, height, Component.empty(), (Mth.clamp(value, min, max) - min) / (max - min));
		this.min = min;
		this.max = max;
		this.step = step;
		this.label = label;
		this.onChange = onChange;
		this.updateMessage();
	}

	public double get() {
		double raw = this.min + this.value * (this.max - this.min);
		double snapped = Math.round(raw / this.step) * this.step;
		return Mth.clamp(snapped, this.min, this.max);
	}

	@Override
	protected void updateMessage() {
		this.setMessage(this.label.apply(this.get()));
	}

	@Override
	protected void applyValue() {
		this.onChange.accept(this.get());
	}
}
