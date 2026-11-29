use hikaria_installer::sfx::pack_directory_to_sfx;
use std::path::PathBuf;
use std::process;

fn main() {
    let args: Vec<String> = std::env::args().collect();
    if args.len() != 4 {
        eprintln!(
            "Usage: {} <installer-stub.exe> <app-image-dir> <output-setup.exe>",
            args.first().map(String::as_str).unwrap_or("pack-installer")
        );
        process::exit(2);
    }
    let stub = PathBuf::from(&args[1]);
    let app_dir = PathBuf::from(&args[2]);
    let output = PathBuf::from(&args[3]);

    match pack_directory_to_sfx(&stub, &app_dir, &output) {
        Ok(summary) => {
            println!(
                "Packed {} files into {} ({:.2} MiB, crc32={:#010x})",
                summary.file_count,
                output.display(),
                summary.total_bytes as f64 / (1024.0 * 1024.0),
                summary.payload_crc32
            );
        }
        Err(err) => {
            eprintln!("Failed to pack installer: {err}");
            process::exit(1);
        }
    }
}
