/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.broadcast

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patcher.util.smali.InlineSmaliCompiler
import app.morphe.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

import app.morphe.patches.music.broadcast.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val REG_PLAYER_RESPONSE = 9

@Suppress("unused")
val broadcastVideoIdPatch = bytecodePatch(
    name = "Broadcast video ID",
    description = "Broadcasts the video ID and authorized caption tracks of the currently playing track via Android broadcast intent so external apps can receive it.",
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    execute {
        val videoIdClass = VideoIdFingerprint.classDef

        VideoIdFingerprint.method.apply {
            // Find the interface call on PlayerResponseModel that returns the video ID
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

            // Resolve Subtitle Controller & Subtitle Track classes/methods dynamically
            val subtitleControllerClass = SubtitleControllerFingerprint.classDef
            val subtitleTrackClass = SubtitleTrackFingerprint.classDef

            // Factory method on SubtitleController taking (playerResponseModel, Context)
            val subtitleControllerFactoryMethod = subtitleControllerClass.methods.first { method ->
                (method.accessFlags and AccessFlags.STATIC.value != 0) &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0] == playerResponseModelClass &&
                        method.parameterTypes[1] == "Landroid/content/Context;"
            }
            val subtitleControllerFactoryCall = "invoke-static { v$REG_PLAYER_RESPONSE, v1 }, " +
                    "${subtitleControllerClass.type}->${subtitleControllerFactoryMethod.name}(${subtitleControllerFactoryMethod.parameterTypes.joinToString("")})${subtitleControllerFactoryMethod.returnType}"

            // Method on SubtitleController returning List<SubtitleTrack>
            val getSubtitleTracksMethod = subtitleControllerClass.methods.first { method ->
                (method.accessFlags and AccessFlags.STATIC.value == 0) &&
                        method.parameterTypes.isEmpty() &&
                        method.returnType == "Ljava/util/List;"
            }
            val getSubtitleTracksCall = "invoke-virtual { v4 }, " +
                    "${subtitleControllerClass.type}->${getSubtitleTracksMethod.name}()Ljava/util/List;"

            // Method on SubtitleTrack checking if it is DISABLE_CAPTIONS_OPTION
            val isDisableCaptionsMethod = subtitleTrackClass.methods.first { method ->
                method.returnType == "Z" && method.parameterTypes.isEmpty() &&
                        method.implementation?.instructions?.any { inst ->
                            (inst as? ReferenceInstruction)?.reference?.let { ref ->
                                (ref as? StringReference)?.string == "DISABLE_CAPTIONS_OPTION"
                            } == true
                        } == true
            }
            val isDisableCaptionsCall = "invoke-virtual { v5 }, " +
                    "${subtitleTrackClass.type}->${isDisableCaptionsMethod.name}()Z"

            // Method on SubtitleTrack returning language code (called inside isDisableCaptionsMethod)
            val getCaptionLangMethodRef = isDisableCaptionsMethod.implementation!!.instructions
                .filterIsInstance<ReferenceInstruction>()
                .mapNotNull { it.reference as? MethodReference }
                .first { it.definingClass == subtitleTrackClass.type && it.returnType == "Ljava/lang/String;" }
            val getCaptionLangCall = "invoke-virtual { v5 }, " +
                    "${subtitleTrackClass.type}->${getCaptionLangMethodRef.name}()Ljava/lang/String;"

            // Method on SubtitleTrack returning timedtext URL
            val buildWithNewUrlMethod = subtitleTrackClass.methods.first { method ->
                method.parameterTypes.size == 1 &&
                        method.parameterTypes[0] == "Ljava/lang/String;" &&
                        method.returnType == subtitleTrackClass.type
            }
            val getCaptionUrlMethodRef = buildWithNewUrlMethod.implementation!!.instructions
                .filterIsInstance<ReferenceInstruction>()
                .mapNotNull { it.reference as? MethodReference }
                .first { it.definingClass == subtitleTrackClass.type && it.returnType == "Ljava/lang/String;" && it.name != getCaptionLangMethodRef.name }
            val getCaptionUrlCall = "invoke-virtual { v5 }, " +
                    "${subtitleTrackClass.type}->${getCaptionUrlMethodRef.name}()Ljava/lang/String;"

            val smali = """
                $videoIdCall
                move-result-object v0
                if-eqz v0, :return_out

                # Get Application Context from framework
                invoke-static {}, Landroid/app/ActivityThread;->currentApplication()Landroid/app/Application;
                move-result-object v1
                if-eqz v1, :return_out

                # Initialize captionUrl (v2) and captionLang (v3) as null
                const/4 v2, 0x0
                const/4 v3, 0x0

                :try_start_captions
                $subtitleControllerFactoryCall
                move-result-object v4
                if-eqz v4, :captions_done

                $getSubtitleTracksCall
                move-result-object v4
                if-eqz v4, :captions_done

                invoke-interface { v4 }, Ljava/util/List;->iterator()Ljava/util/Iterator;
                move-result-object v4

                :loop_tracks
                invoke-interface { v4 }, Ljava/util/Iterator;->hasNext()Z
                move-result v5
                if-eqz v5, :captions_done

                invoke-interface { v4 }, Ljava/util/Iterator;->next()Ljava/lang/Object;
                move-result-object v5
                check-cast v5, ${subtitleTrackClass.type}

                $isDisableCaptionsCall
                move-result v6
                if-nez v6, :loop_tracks

                $getCaptionUrlCall
                move-result-object v6
                if-eqz v6, :loop_tracks

                invoke-virtual { v6 }, Ljava/lang/String;->isEmpty()Z
                move-result v7
                if-nez v7, :loop_tracks

                # Valid caption track found!
                move-object v2, v6
                $getCaptionLangCall
                move-result-object v3
                goto :captions_done

                :try_end_captions
                .catch Ljava/lang/Throwable; {:try_start_captions .. :try_end_captions} :catch_captions

                :catch_captions
                # Exception swallowed safely

                :captions_done

                # Log video ID to Logcat
                const-string v4, "MorpheBroadcast"
                invoke-static { v4, v0 }, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I

                # Broadcast 1: app.morphe.music.METADATA_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "app.morphe.music.METADATA_CHANGED"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;

                if-eqz v2, :skip_caps_1
                const-string v5, "captionUrl"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "caption_url"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                if-eqz v3, :skip_caps_1
                const-string v5, "captionLang"
                invoke-virtual {v4, v5, v3 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                :skip_caps_1
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                # Broadcast 2: com.google.android.apps.youtube.music.METADATA_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "com.google.android.apps.youtube.music.METADATA_CHANGED"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual {v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual {v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;

                if-eqz v2, :skip_caps_2
                const-string v5, "captionUrl"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "caption_url"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                if-eqz v3, :skip_caps_2
                const-string v5, "captionLang"
                invoke-virtual {v4, v5, v3 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                :skip_caps_2
                invoke-virtual { v1, v4 }, Landroid/content/Context;->sendBroadcast(Landroid/content/Intent;)V

                # Broadcast 3: app.morphe.patches.music.VIDEO_ID_CHANGED
                new-instance v4, Landroid/content/Intent;
                const-string v5, "app.morphe.patches.music.VIDEO_ID_CHANGED"
                invoke-direct { v4, v5 }, Landroid/content/Intent;-><init>(Ljava/lang/String;)V

                const-string v5, "videoId"
                invoke-virtual {v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "video_id"
                invoke-virtual {v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "id"
                invoke-virtual { v4, v5, v0 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;

                if-eqz v2, :skip_caps_3
                const-string v5, "captionUrl"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                const-string v5, "caption_url"
                invoke-virtual {v4, v5, v2 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                if-eqz v3, :skip_caps_3
                const-string v5, "captionLang"
                invoke-virtual {v4, v5, v3 }, Landroid/content/Intent;->putExtra(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;
                :skip_caps_3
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
