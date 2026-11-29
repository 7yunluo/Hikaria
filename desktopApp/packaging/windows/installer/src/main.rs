#![cfg_attr(windows, windows_subsystem = "windows")]

use hikaria_installer::config::parse_cli_args;

#[cfg(windows)]
fn main() {
    let cli = parse_cli_args(std::env::args());
    if cli.silent {
        let code = hikaria_installer::win_ops::run_silent(&cli);
        std::process::exit(code);
    }
    hikaria_installer::ui::run(cli);
}

#[cfg(not(windows))]
fn main() {
    let _cli = parse_cli_args(std::env::args());
    eprintln!("hikaria-installer is a Windows installer binary. Use pack-installer to bundle app images.");
    std::process::exit(1);
}
