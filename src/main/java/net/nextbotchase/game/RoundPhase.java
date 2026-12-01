package net.nextbotchase.game;

public enum RoundPhase {
	/** No round running. Players can walk around freely. */
	LOBBY,
	/** Head start: players can run, nextbots have not spawned yet. */
	COUNTDOWN,
	/** Nextbots are hunting. */
	RUNNING,
	/** Round is over, results are shown for a few seconds. */
	ENDING
}
