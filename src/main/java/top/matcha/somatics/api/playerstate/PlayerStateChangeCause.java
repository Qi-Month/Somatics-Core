package top.matcha.somatics.api.playerstate;

public enum PlayerStateChangeCause {
	INITIALIZED,
	ADDED,
	CONSUMED,
	SET,
	RESET,
	REGEN,
	RESPAWN_RESET,
	MAX_CLAMPED
}