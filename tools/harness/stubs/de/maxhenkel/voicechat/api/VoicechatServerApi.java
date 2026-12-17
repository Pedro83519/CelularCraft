package de.maxhenkel.voicechat.api;
import java.util.UUID;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
public interface VoicechatServerApi extends VoicechatApi {
	VoicechatConnection getConnectionOf(UUID id);
	ServerLevel fromServerLevel(Object level);
	StaticAudioChannel createStaticAudioChannel(UUID channelId, ServerLevel level, VoicechatConnection connection);
}
