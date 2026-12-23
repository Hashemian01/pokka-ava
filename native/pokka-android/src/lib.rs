use jni::objects::{JClass, JObject, JString, JValue};
use jni::sys::{jboolean, jfloat, jint, jlong, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use pokka_core::chunking;
use pokka_core::frontend::{detect_language, PokkaFrontend, StreamSilenceTrimmer};
use pokka_core::mimi::MimiEncoder;
use pokka_core::model::{GenParams, PokkaModel};
use serde_json::json;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::Instant;

const SAMPLE_RATE_HZ: usize = 24_000;
const FADE_SAMPLES: usize = 120; // 5 ms fade at 24 kHz

struct PokkaEngineHandle {
    model: PokkaModel,
    frontend: PokkaFrontend,
    bundle_dir: PathBuf,
    cancel_flag: Arc<AtomicBool>,
    has_mimi_encoder: bool,
}

fn throw_runtime(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    bundle_dir: JString,
) -> jlong {
    let dir_str: String = match env.get_string(&bundle_dir) {
        Ok(s) => s.into(),
        Err(e) => {
            throw_runtime(&mut env, &format!("Invalid bundleDir string: {e}"));
            return 0;
        }
    };
    let path = PathBuf::from(&dir_str);

    // Model is already Q8 quantized in pokka-mini-q8 (pass false to keep pre-quantized weights intact)
    let model = match PokkaModel::from_dir(&path, false) {
        Ok(m) => m,
        Err(e) => {
            throw_runtime(&mut env, &format!("PokkaModel::from_dir failed: {e}"));
            return 0;
        }
    };

    let frontend = match PokkaFrontend::from_bundle_dir(&path) {
        Ok(f) => f,
        Err(e) => {
            throw_runtime(&mut env, &format!("PokkaFrontend::from_bundle_dir failed: {e}"));
            return 0;
        }
    };

    let cfg_text = std::fs::read_to_string(path.join("config.json")).unwrap_or_default();
    let has_mimi = serde_json::from_str::<serde_json::Value>(&cfg_text)
        .ok()
        .and_then(|v| v.get("mimi_encoder_only").and_then(|b| b.as_bool()))
        .unwrap_or(false);

    let handle = Box::new(PokkaEngineHandle {
        model,
        frontend,
        bundle_dir: path,
        cancel_flag: Arc::new(AtomicBool::new(false)),
        has_mimi_encoder: has_mimi,
    });
    Box::into_raw(handle) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeRelease(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut PokkaEngineHandle));
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeCancel(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
        engine.cancel_flag.store(true, Ordering::SeqCst);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeGetInfoJson<'a>(
    env: JNIEnv<'a>,
    _class: JClass<'a>,
    handle: jlong,
) -> JString<'a> {
    if handle == 0 {
        return env.new_string("{}").unwrap();
    }
    let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
    let mut voice_ids: Vec<&String> = engine.model.preset_voices.keys().collect();
    voice_ids.sort();
    let info = json!({
        "version": engine.model.config.version.clone().unwrap_or_else(|| "pokka-mini-1.0-q8".into()),
        "sample_rate": SAMPLE_RATE_HZ,
        "voices_count": voice_ids.len(),
        "voice_ids": voice_ids,
        "has_mimi_encoder": engine.has_mimi_encoder,
        "bundle_dir": engine.bundle_dir.to_string_lossy(),
        "arch": engine.model.config.arch,
        "defaults": engine.model.config.defaults,
    });
    env.new_string(info.to_string()).unwrap()
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeHasMimiEncoder(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jboolean {
    if handle == 0 {
        return JNI_FALSE;
    }
    let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
    if engine.has_mimi_encoder { JNI_TRUE } else { JNI_FALSE }
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeDetectLanguage<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    text: JString<'a>,
) -> JString<'a> {
    let text_str: String = env.get_string(&text).map(|s| s.into()).unwrap_or_default();
    let lang = detect_language(&text_str);
    env.new_string(lang).unwrap()
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeNormalize<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    handle: jlong,
    lang: JString<'a>,
    variety: JString<'a>,
    text: JString<'a>,
) -> JString<'a> {
    if handle == 0 {
        return text;
    }
    let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
    let lang_str: String = env.get_string(&lang).map(|s| s.into()).unwrap_or_else(|_| "fa".into());
    let var_str: String = env.get_string(&variety).map(|s| s.into()).unwrap_or_default();
    let text_str: String = env.get_string(&text).map(|s| s.into()).unwrap_or_default();
    let var_opt = if var_str.is_empty() { None } else { Some(var_str.as_str()) };
    let normalized = engine.frontend.normalize(&lang_str, &text_str, var_opt);
    env.new_string(normalized).unwrap()
}

const TARGET_SPEECH_RMS: f32 = 0.12; // ~ -18.4 dBFS comfortable studio speech level
const MIN_NORM_GAIN: f32 = 0.35;
const MAX_NORM_GAIN: f32 = 3.0;
const RMS_FRAME_SAMPLES: usize = 240; // 10 ms at 24 kHz
const RMS_ABS_GATE: f32 = 0.01; // -40 dBFS noise/silence floor
const MAX_NORM_BUFFER_SAMPLES: usize = SAMPLE_RATE_HZ * 4; // cap latency for very long chunks

fn compute_active_speech_rms(samples: &[f32]) -> Option<f32> {
    if samples.len() < RMS_FRAME_SAMPLES {
        let mean_sq = samples.iter().map(|s| s * s).sum::<f32>() / samples.len().max(1) as f32;
        let rms = mean_sq.sqrt();
        return if rms >= RMS_ABS_GATE { Some(rms) } else { None };
    }

    // Pass 1: compute per-frame RMS above absolute noise floor
    let mut frame_rms = Vec::with_capacity(samples.len() / RMS_FRAME_SAMPLES);
    let mut pass1_sq = 0.0f64;
    let mut pass1_count = 0usize;
    for frame in samples.chunks_exact(RMS_FRAME_SAMPLES) {
        let sq = frame.iter().map(|&s| (s * s) as f64).sum::<f64>() / RMS_FRAME_SAMPLES as f64;
        let rms = sq.sqrt() as f32;
        if rms >= RMS_ABS_GATE {
            frame_rms.push(rms);
            pass1_sq += sq;
            pass1_count += 1;
        }
    }
    if pass1_count == 0 {
        return None;
    }

    // Pass 2: relative gate (-20 dB below active mean) to exclude soft breaths/tails
    let initial_rms = (pass1_sq / pass1_count as f64).sqrt() as f32;
    let rel_gate = (initial_rms * 0.1).max(RMS_ABS_GATE);
    let mut pass2_sq = 0.0f64;
    let mut pass2_count = 0usize;
    for rms in frame_rms {
        if rms >= rel_gate {
            pass2_sq += (rms * rms) as f64;
            pass2_count += 1;
        }
    }
    if pass2_count == 0 {
        return Some(initial_rms);
    }
    Some((pass2_sq / pass2_count as f64).sqrt() as f32)
}

#[inline]
fn soft_limit(sample: f32) -> f32 {
    let ax = sample.abs();
    if ax <= 0.85 {
        sample
    } else {
        let excess = (ax - 0.85) / 0.15;
        sample.signum() * (0.85 + 0.14 * excess.tanh())
    }
}

fn compute_chunk_gain(samples: &[f32]) -> f32 {
    match compute_active_speech_rms(samples) {
        Some(rms) if rms > 1e-4 => (TARGET_SPEECH_RMS / rms).clamp(MIN_NORM_GAIN, MAX_NORM_GAIN),
        _ => 1.0,
    }
}

fn apply_gain_and_limit(samples: &mut [f32], gain: f32) {
    for s in samples.iter_mut() {
        *s = soft_limit(*s * gain);
    }
}

fn emit_pcm_i16(
    env: &mut JNIEnv,
    callback: &JObject,
    pcm_f32: &[f32],
    chunk_index: jint,
    chunk_total: jint,
) -> bool {
    if pcm_f32.is_empty() {
        return true;
    }
    let mut pcm_i16 = Vec::with_capacity(pcm_f32.len());
    for &sample in pcm_f32 {
        let clamped = soft_limit(sample).clamp(-1.0, 1.0);
        pcm_i16.push((clamped * 32767.0) as i16);
    }
    let jarr = match env.new_short_array(pcm_i16.len() as i32) {
        Ok(a) => a,
        Err(_) => return false,
    };
    if env.set_short_array_region(&jarr, 0, &pcm_i16).is_err() {
        return false;
    }
    let res = env.call_method(
        callback,
        "onPcmChunk",
        "([SII)Z",
        &[
            JValue::Object(&jarr.into()),
            JValue::Int(chunk_index),
            JValue::Int(chunk_total),
        ],
    );
    match res {
        Ok(val) => val.z().unwrap_or(false),
        Err(_) => false,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeStreamSynthesize<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    handle: jlong,
    text: JString<'a>,
    lang: JString<'a>,
    variety: JString<'a>,
    voice_id: JString<'a>,
    temp: jfloat,
    eos_threshold: jfloat,
    steps_after_eos: jint,
    min_steps_before_eos: jint,
    max_steps: jint,
    chunk_frames: jint,
    seed: jlong,
    callback: JObject<'a>,
) -> JString<'a> {
    let empty_err = |env: &mut JNIEnv<'a>, msg: &str| -> JString<'a> {
        let s = json!({ "ok": false, "error": msg }).to_string();
        env.new_string(s).unwrap()
    };

    if handle == 0 {
        return empty_err(&mut env, "Pokka engine handle is null");
    }

    let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
    engine.cancel_flag.store(false, Ordering::SeqCst);

    let text_str: String = match env.get_string(&text) {
        Ok(s) => s.into(),
        Err(e) => return empty_err(&mut env, &format!("Invalid text: {e}")),
    };
    let lang_str: String = env.get_string(&lang).map(|s| s.into()).unwrap_or_else(|_| "fa".into());
    let var_str: String = env.get_string(&variety).map(|s| s.into()).unwrap_or_default();
    let voice_str: String = env.get_string(&voice_id).map(|s| s.into()).unwrap_or_else(|_| "fa".into());

    let effective_lang = if lang_str == "auto" {
        detect_language(&text_str)
    } else {
        lang_str.as_str()
    };
    let var_opt = if var_str.is_empty() { None } else { Some(var_str.as_str()) };

    let (voice_frames, voice_latents) = match engine.model.resolve_voice(&voice_str, var_opt) {
        Ok(v) => v,
        Err(e) => return empty_err(&mut env, &e),
    };

    let max_tokens = chunking::default_max_tokens(effective_lang);
    let chunks = engine.frontend.split_text_for_tts(&text_str, effective_lang, var_opt, max_tokens);
    if chunks.is_empty() {
        return empty_err(&mut env, "Text produced no synthesis chunks");
    }

    let total_chunks = chunks.len() as jint;
    let total_start = Instant::now();
    let mut first_audio_ms: Option<f64> = None;
    let mut total_steps = 0usize;
    let mut total_samples = 0usize;
    let mut cancelled = false;

    for (idx, (chunk_text, is_para_break)) in chunks.iter().enumerate() {
        if engine.cancel_flag.load(Ordering::SeqCst) {
            cancelled = true;
            break;
        }
        let token_ids = engine.frontend.encode(effective_lang, chunk_text, var_opt);
        if token_ids.is_empty() {
            continue;
        }

        let params = GenParams {
            temp: temp.clamp(0.0, 1.5),
            eos_threshold: eos_threshold.clamp(-6.0, 0.0),
            steps_after_eos: steps_after_eos.max(0) as usize,
            min_steps_before_eos: min_steps_before_eos.max(1) as usize,
            max_steps: max_steps.clamp(32, 1000) as usize,
            chunk_frames: chunk_frames.clamp(1, 8) as usize,
            seed: (seed as u64).wrapping_add(idx as u64),
        };

        let mut trimmer = StreamSilenceTrimmer::new(FADE_SAMPLES);
        let cancel_ref = Arc::clone(&engine.cancel_flag);
        let chunk_idx_j = (idx + 1) as jint;

        // Buffer each sentence chunk (up to 4s) to measure active-speech RMS and apply
        // a single constant gain per sentence — eliminates inter-chunk volume jumps with zero pumping.
        let mut chunk_buf: Vec<f32> = Vec::with_capacity(SAMPLE_RATE_HZ * 2);
        let mut locked_gain: Option<f32> = None;

        let stats = engine.model.stream_until(
            &token_ids,
            voice_latents,
            voice_frames,
            &params,
            None,
            |pcm| {
                if cancel_ref.load(Ordering::SeqCst) {
                    cancelled = true;
                    return false;
                }
                if let Some(trimmed) = trimmer.push(pcm) {
                    if let Some(gain) = locked_gain {
                        let mut out = trimmed;
                        apply_gain_and_limit(&mut out, gain);
                        if first_audio_ms.is_none() {
                            first_audio_ms = Some(total_start.elapsed().as_secs_f64() * 1000.0);
                        }
                        total_samples += out.len();
                        if !emit_pcm_i16(&mut env, &callback, &out, chunk_idx_j, total_chunks) {
                            cancelled = true;
                            return false;
                        }
                    } else {
                        chunk_buf.extend_from_slice(&trimmed);
                        if chunk_buf.len() >= MAX_NORM_BUFFER_SAMPLES {
                            let gain = compute_chunk_gain(&chunk_buf);
                            locked_gain = Some(gain);
                            apply_gain_and_limit(&mut chunk_buf, gain);
                            if first_audio_ms.is_none() {
                                first_audio_ms = Some(total_start.elapsed().as_secs_f64() * 1000.0);
                            }
                            total_samples += chunk_buf.len();
                            if !emit_pcm_i16(&mut env, &callback, &chunk_buf, chunk_idx_j, total_chunks) {
                                cancelled = true;
                                return false;
                            }
                            chunk_buf.clear();
                        }
                    }
                }
                true
            },
        );
        total_steps += stats.steps;

        if !cancelled {
            if let Some(tail) = trimmer.finish() {
                if let Some(gain) = locked_gain {
                    let mut out = tail;
                    apply_gain_and_limit(&mut out, gain);
                    total_samples += out.len();
                    if !emit_pcm_i16(&mut env, &callback, &out, chunk_idx_j, total_chunks) {
                        cancelled = true;
                    }
                } else {
                    chunk_buf.extend_from_slice(&tail);
                }
            }
        }

        if !cancelled && !chunk_buf.is_empty() {
            let gain = locked_gain.unwrap_or_else(|| compute_chunk_gain(&chunk_buf));
            apply_gain_and_limit(&mut chunk_buf, gain);
            if first_audio_ms.is_none() {
                first_audio_ms = Some(total_start.elapsed().as_secs_f64() * 1000.0);
            }
            total_samples += chunk_buf.len();
            if !emit_pcm_i16(&mut env, &callback, &chunk_buf, chunk_idx_j, total_chunks) {
                cancelled = true;
            }
            chunk_buf.clear();
        }

        // Insert natural pause between chunks/paragraphs
        if !cancelled && idx + 1 < chunks.len() {
            let pause_samples = if *is_para_break { 8400 } else { 3120 }; // 350ms / 130ms
            let silence = vec![0.0f32; pause_samples];
            total_samples += pause_samples;
            if !emit_pcm_i16(&mut env, &callback, &silence, chunk_idx_j, total_chunks) {
                cancelled = true;
            }
        }

        if cancelled {
            break;
        }
    }

    let total_ms = total_start.elapsed().as_secs_f64() * 1000.0;
    let audio_s = total_samples as f64 / SAMPLE_RATE_HZ as f64;
    let rtf = if audio_s > 0.0 { (total_ms / 1000.0) / audio_s } else { 0.0 };

    let result = json!({
        "ok": true,
        "cancelled": cancelled,
        "chunks": total_chunks,
        "steps": total_steps,
        "samples": total_samples,
        "sample_rate": SAMPLE_RATE_HZ,
        "duration_s": audio_s,
        "ttfa_ms": first_audio_ms.unwrap_or(total_ms),
        "total_ms": total_ms,
        "rtf": rtf,
    });
    env.new_string(result.to_string()).unwrap()
}

#[no_mangle]
pub extern "system" fn Java_com_example_tts_PokkaNative_nativeEncodeVoiceWav(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    pcm_samples: jni::objects::JFloatArray,
    out_safetensors_path: JString,
) -> jboolean {
    // Voice cloning support via MimiEncoder in pokka-mini-q8
    if handle == 0 {
        return JNI_FALSE;
    }
    let engine = unsafe { &*(handle as *const PokkaEngineHandle) };
    let out_path: String = match env.get_string(&out_safetensors_path) {
        Ok(s) => s.into(),
        Err(_) => return JNI_FALSE,
    };
    let len = match env.get_array_length(&pcm_samples) {
        Ok(l) => l as usize,
        Err(_) => return JNI_FALSE,
    };
    let mut samples = vec![0.0f32; len];
    if env.get_float_array_region(&pcm_samples, 0, &mut samples).is_err() {
        return JNI_FALSE;
    }
    let mimi = match MimiEncoder::from_file(engine.bundle_dir.join("model.safetensors")) {
        Ok(m) => m,
        Err(e) => {
            throw_runtime(&mut env, &format!("MimiEncoder load failed: {e}"));
            return JNI_FALSE;
        }
    };
    let latents = match mimi.encode(&samples) {
        Ok(l) => l,
        Err(e) => {
            throw_runtime(&mut env, &format!("MimiEncoder encode failed: {e}"));
            return JNI_FALSE;
        }
    };
    let frames = latents.len() / 32;
    if frames == 0 {
        return JNI_FALSE;
    }
    let header_json = serde_json::json!({
        "voice_latents": {
            "dtype": "F32",
            "shape": [frames, 32],
            "data_offsets": [0, latents.len() * 4]
        }
    })
    .to_string();
    let mut header_bytes = header_json.into_bytes();
    while header_bytes.len() % 8 != 0 {
        header_bytes.push(b' ');
    }
    let mut file_bytes = Vec::with_capacity(8 + header_bytes.len() + latents.len() * 4);
    file_bytes.extend_from_slice(&(header_bytes.len() as u64).to_le_bytes());
    file_bytes.extend_from_slice(&header_bytes);
    for v in &latents {
        file_bytes.extend_from_slice(&v.to_le_bytes());
    }
    match std::fs::write(&out_path, &file_bytes) {
        Ok(_) => JNI_TRUE,
        Err(e) => {
            throw_runtime(&mut env, &format!("Failed writing voice safetensors: {e}"));
            JNI_FALSE
        }
    }
}
