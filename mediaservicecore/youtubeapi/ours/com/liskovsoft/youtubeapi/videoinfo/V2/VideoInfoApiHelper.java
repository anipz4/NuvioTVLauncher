package com.liskovsoft.youtubeapi.videoinfo.V2;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.youtubeapi.app.AppService;
import com.liskovsoft.youtubeapi.app.PoTokenGate;
import com.liskovsoft.youtubeapi.app.ReloadPlaybackGate;
import com.liskovsoft.youtubeapi.app.playerdata.PlayerExtractorCache;
import com.liskovsoft.youtubeapi.app.visitor.ClientVisitorService;
import com.liskovsoft.youtubeapi.common.helpers.AppClient;
import com.liskovsoft.youtubeapi.common.helpers.QueryBuilder;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;

public class VideoInfoApiHelper {
    /** As the builder sends for its WEB_DUMMY client */
    private static final int ANY_SIGNATURE_TIMESTAMP = 20522;

    public static String getVideoInfoQuery(AppClient client, String videoId, String clickTrackingParams) {
        return createCheckedQuery(client, videoId, clickTrackingParams, client == AppClient.GEO);
    }

    /**
     * NOTE: enableGeoFix - Should use protobuf to bypass geo blocking.
     */
    private static String createCheckedQuery(AppClient client, String videoId, String clickTrackingParams, boolean enableGeoFix) {
        // Important: use only for the clients that don't support auth.
        // Otherwise, google suggestions and history won't work (visitor data bug)
        return new QueryBuilder(client)
                .setVideoId(videoId)
                .setClickTrackingParams(clickTrackingParams)
                .setPoToken(PoTokenGate.getPoToken(client, videoId))
                .setVisitorData(ClientVisitorService.getVisitorData(client))
                .setReloadPlaybackToken(ReloadPlaybackGate.getToken(videoId))
                .setLivingRoomPoTokenId(PoTokenGate.getLivingRoomPoTokenId(client))
                .setSignatureTimestamp(getSignatureTimestamp(client))
                .enableGeoFix(enableGeoFix) // may break other functionality
                .build();
    }

    /**
     * Nuvio fork: the last web player's, for a client that doesn't need the player's scripts: its lookup doesn't wait for them. Null
     * (the builder asks the player) for the others.
     */
    private static Integer getSignatureTimestamp(AppClient client) {
        if (AppService.needsPlayerScripts(client)) {
            return null;
        }

        PlayerExtractorCache player = MediaServiceData.instance().getPlayerExtractorCache();
        int kept = player != null ? Helpers.parseInt(player.getSignatureTimestamp()) : -1;

        return kept > 0 ? kept : ANY_SIGNATURE_TIMESTAMP;
    }
}
