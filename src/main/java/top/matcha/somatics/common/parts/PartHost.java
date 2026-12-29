package top.matcha.somatics.common.parts;

import org.jetbrains.annotations.Nullable;

public interface PartHost {

	@Nullable
	PartAttachment somatics$getAttachment();

	@Nullable
	PartAttachment somatics$getOrCreateAttachment();

	void somatics$onHostIdChanged(int hostId);
}