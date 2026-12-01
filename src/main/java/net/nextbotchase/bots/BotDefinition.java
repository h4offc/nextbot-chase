package net.nextbotchase.bots;

/**
 * One nextbot, stored as config/nextbotchase/nextbots/&lt;id&gt;/bot.json next to its picture and sounds.
 */
public final class BotDefinition {
	public String name = "Nextbot";
	public boolean enabled = true;
	/** Multiplies the speed from the settings. */
	public double speed = 1.0;
	/** Height of the picture in blocks. */
	public double size = 2.2;
	/** File names inside the bot's folder. Sounds are optional (null = default sound). */
	public String image;
	public String chaseSound;
	public String caughtSound;

	/** Folder name, not stored in the json. */
	public transient String id;

	public boolean isGif() {
		return image != null && image.toLowerCase(java.util.Locale.ROOT).endsWith(".gif");
	}
}
