//! SwiftFloris binding for the four WMLM source modules selected by build.ps1.
//! No application services, databases or filesystem paths cross this boundary.

use jni::objects::{JByteArray, JObject, JString};
use jni::sys::{jboolean, jstring};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Arc, OnceLock};

#[path = "../.engine/dot.rs"]
mod dot;
#[path = "../.engine/lm.rs"]
mod lm;
#[path = "../.engine/sort.rs"]
mod sort;
#[path = "../.engine/vocab.rs"]
mod vocab;

#[cfg(test)]
#[path = "../.engine/testing.rs"]
mod testing;

mod kernels {
    #[cfg(all(test, target_arch = "aarch64"))]
    pub(crate) use crate::active as detected;
    pub(crate) use crate::dot;
    #[cfg(test)]
    pub(crate) use crate::testing;
}

// Input is NFC-normalized by Kotlin. Only the Romanized model is loaded.
mod word_key {
    pub fn of_str(value: &str) -> String {
        value.to_lowercase()
    }
}

#[cfg(target_arch = "aarch64")]
pub(crate) struct Features {
    neon: bool,
    dotprod: bool,
}

#[cfg(target_arch = "aarch64")]
pub(crate) fn active() -> &'static Features {
    static CAPABILITIES: OnceLock<Features> = OnceLock::new();
    CAPABILITIES.get_or_init(|| Features {
        neon: std::arch::is_aarch64_feature_detected!("neon"),
        dotprod: std::arch::is_aarch64_feature_detected!("dotprod"),
    })
}

static MODEL: OnceLock<Arc<lm::Lm>> = OnceLock::new();

fn open(bytes: Vec<u8>) -> Option<Arc<lm::Lm>> {
    let model = lm::Lm::open(bytes)?;
    (model.langs == ["en", "bn_rom"]).then(|| Arc::new(model))
}

fn predict(model: Arc<lm::Lm>, context: &str) -> String {
    // Reuse weights only. Drop the KV cache and tokens at the end of each request.
    let mut session = lm::Session::new(model);
    let history: Vec<&str> = context.split_whitespace().take(8).collect();
    session.set_context(
        lm::Prefix {
            lang: 1,
            register: 1,
            field: 1,
        },
        &history,
    );
    let mut output = String::new();
    for (word, logp) in session.top(8, f32::NEG_INFINITY) {
        if logp.is_finite() && !word.contains(['\t', '\n']) {
            use std::fmt::Write;
            let _ = writeln!(output, "{}\t{}", word, logp.exp());
        }
    }
    output
}

#[no_mangle]
pub extern "system" fn Java_dev_patrickgold_florisboard_ime_nlp_wm_BanglishEngine_loadModel(
    env: JNIEnv,
    _: JObject,
    input: JByteArray,
) -> jboolean {
    catch_unwind(AssertUnwindSafe(|| {
        if MODEL.get().is_some() {
            return true;
        }
        let Some(model) = env.convert_byte_array(&input).ok().and_then(open) else {
            return false;
        };
        MODEL.set(model).is_ok()
    }))
    .unwrap_or(false) as jboolean
}

#[no_mangle]
pub extern "system" fn Java_dev_patrickgold_florisboard_ime_nlp_wm_BanglishEngine_forecast(
    mut env: JNIEnv,
    _: JObject,
    input: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let model = MODEL.get()?.clone();
        let text: String = env.get_string(&input).ok()?.into();
        env.new_string(predict(model, &text))
            .ok()
            .map(|s| s.into_raw())
    }))
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn english_banglish_asset_predicts_whole_words() {
        let model =
            open(std::fs::read("../../app/src/main/assets/offline/bn_rom_context.wmlm").unwrap())
                .unwrap();
        for context in [
            "ki",
            "ami actually kalke busy",
            "ami ajke university te",
            "tumi ki",
            "kalke meeting",
            "i want to",
        ] {
            let response = predict(model.clone(), context);
            let top = response.split_once('\t').unwrap().0;
            let extended = format!("{context} {top}");
            let next = predict(model.clone(), &extended);
            let mut timings = Vec::new();
            for _ in 0..25 {
                let start = std::time::Instant::now();
                std::hint::black_box(predict(model.clone(), context));
                timings.push(start.elapsed().as_micros());
            }
            timings.sort_unstable();
            let mut contrast = lm::Session::new(model.clone());
            contrast.set_context(
                lm::Prefix {
                    lang: 1,
                    ..Default::default()
                },
                &context.split_whitespace().collect::<Vec<_>>(),
            );
            println!(
                "{} median_us={} p95_us={} second={} neutral={:?}",
                context,
                timings[12],
                timings[23],
                next.lines().take(3).collect::<Vec<_>>().join(" / "),
                contrast.top(3, f32::NEG_INFINITY)
            );
            let values: Vec<f32> = response
                .lines()
                .map(|line| {
                    let (word, score) = line.split_once('\t').unwrap();
                    assert!(word.chars().any(char::is_alphabetic));
                    score.parse().unwrap()
                })
                .collect();
            assert_eq!(values.len(), 8);
            assert!(values.iter().all(|p| (0.0..=1.0).contains(p)));
            assert!(values.windows(2).all(|pair| pair[0] >= pair[1]));
            println!(
                "{} -> {}",
                context,
                response.lines().take(3).collect::<Vec<_>>().join(" / ")
            );
        }
    }
}
