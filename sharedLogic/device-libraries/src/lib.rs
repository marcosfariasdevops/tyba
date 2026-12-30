//! Both libraries over one Rust standard library. Each brought its own to the iOS app, and Apple's linker takes only three routines that
//! unwind the stack: C++'s, Objective-C's and one of Rust's (ADR 0032).

pub use tybaspeech::c_api as speech;
pub use tybatranslation::c_api as translation;
