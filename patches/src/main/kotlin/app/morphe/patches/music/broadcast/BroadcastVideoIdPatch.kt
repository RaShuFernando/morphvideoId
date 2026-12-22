/*
 * Copyright 2026 RaShuFernando.
 * https://github.com/RaShuFernando/morphvideoId
 *
 * Based on Morphe Patches (https://github.com/MorpheApp/morphe-patches).
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.broadcast

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patcher.util.smali.InlineSmaliCompiler
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

import app.morphe.patches.music.broadcast.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val REG_PLAYER_RESPONSE = 9

// Broadcast intent actions kept for compatibility with existing receivers.
private const val ACTION_MORPHE_METADATA = "app.morphe.music.METADATA_CHANGED"
private const val ACTION_YOUTUBE_MUSIC_METADATA = "com.google.android.apps.youtube.music.METADATA_CHANGED"
private const val ACTION_VIDEO_ID_CHANGED = "app.morphe.patches.music.VIDEO_ID_CHANGED"

// Versa's manifest-declared receiver. Implicit broadcasts are not delivered to
// manifest receivers on Android 8+, so Versa also gets an explicit package broadcast.
private const val VERSA_PACKAGE = "com.overlaylyrics.app"

@Suppress("unused")
val broadcastVideoIdPatch = patch(
    name = "Broadcast video ID",
    description = "Broadcasts the video ID of the currently playing track via Android broadcast intents so external apps can receive it.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        val videoIdClass = VideoIdFingerprint.classDef

        VideoIdFingerprint.method.apply {
            // Find the interface call on PlayerResponseModel that returns the video ID.
            val videoIdInterfaceIdx = indexOfFirstInstructionOrThrow {
                val ref = getReference<MethodReference>()
                (opcode == Opcode.INVOKE_INTERFACE_RANGE || opcode == Opcode.INVOKE_INTERFACE) &&
                        ref?.returnType == "Ljava/lang/String;" &&
                        ref.parameterTypes.isEmpty()
            }

            val playerResponseModelClass = (getInstruction<ReferenceInstruction>(videoIdInterfaceIdx)
                .reference as MethodReference).definingClass

            val videoIdCall = "invoke-interface { v$REG_PLAYER_RESPONSE }, " +
                    getInstruction<ReferenceInstruction>(videoIdInterfaceIdx).reference

            val smali = """
                $videoIdCall
                move-result-object v0
                if-eqz v0, :return_out

                # Get Application Context from framework
                invoke-static {}, Landroid/app/ActivityThread;->currentApplication()Landroid/app/Application;
                move-result-object v1
                if-eqz v1, :return_out

                # Log video ID to Logcat
                const-string v4, "MorpheBroadcast"
                invoke-static { v4, v0 }, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I

                # Broadcast 1: app.morphe.music.METADATA_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "$ACTION_MORPHE_METADATA"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                # Broadcast 2: com.google.android.apps.youtube.music.METADATA_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "$ACTION_YOUTUBE_MUSIC_METADATA"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                # Broadcast 3: app.morphe.patches.music.VIDEO_ID_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "$ACTION_VIDEO_ID_CHANGED"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                # Broadcast 4: Explicit broadcast to Versa (works with manifest receivers on Android 8+)
                new-instance v4, Landroid/content/Intent;
                const-string v5, "$ACTION_MORPHE_METADATA"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "$VERSA_PACKAGE"
                invoke-virtual { v4, v5 }, Landroid/content/Intent;->setPackage(Ljava/lang/String;)Landroid/content/Intent;

                const-string v5, "videoId"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                :return_out
                return-void
            """.trimIndent()

            val instructions = InlineSmaliCompiler.compile(
                instructions = smali,
                parameters = playerResponseModelClass,
                registers = 10,
                forStaticMethod = false,
            )

            val broadcastMethod = ImmutableMethod(
                definingClass,
                "broadcastVideoInformation",
                listOf(ImmutableMethodParameter(playerResponseModelClass, emptySet(), null)),
                "V",
                AccessFlags.PRIVATE.value or AccessFlags.FINAL.value,
                emptySet(), null,
                ImmutableMethodImplementation(
                    10,
                    instructions,
                    null, null,
                ),
            ).toMutable()
            videoIdClass.methods.add(broadcastMethod)

            addInstruction(
                videoIdInterfaceIdx + 2,
                "invoke-direct/range { p0 .. p1 }, $definingClass->broadcastVideoInformation($playerResponseModelClass)V",
            )
        }
    }
}
