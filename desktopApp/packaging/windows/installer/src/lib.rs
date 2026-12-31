pub mod config;
pub mod sfx;

#[cfg(windows)]
pub mod ui;
#[cfg(windows)]
pub mod win_ops;

#[cfg(test)]
mod tests {
    use crate::config::{
        extract_exe_path_from_run_command, format_run_command, is_startup_approved_enabled,
        normalize_picked_install_dir, parse_cli_args, validate_install_dir, CliOptions,
        LiuliThemePalette, STARTUP_APPROVED_ENABLED_BYTES,
    };
    use crate::sfx::{
        copy_stub_binary, decode_embedded_icon_premultiplied_bgra, extract_sfx_payload,
        extract_sfx_payload_with_hooks, pack_directory_to_sfx, read_sfx_footer, ExtractProgress,
        SfxFooter, SFX_FOOTER_SIZE, SFX_MAGIC, SFX_VERSION, SFX_VERSION_LZMA2, SFX_VERSION_ZIP,
    };
    use lzma_rust2::{Lzma2Options, Lzma2Writer};
    use std::fs;
    use std::io::{self, Write};
    use std::path::{Path, PathBuf};
    use std::time::{SystemTime, UNIX_EPOCH};
    use zip::write::SimpleFileOptions;
    use zip::ZipWriter;

    fn temp_test_dir(tag: &str) -> PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!("hikaria_inst_test_{tag}_{nanos}"));
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn footer_roundtrip_and_invalid_magic_rejected() {
        let footer = SfxFooter {
            magic: SFX_MAGIC,
            version: SFX_VERSION,
            flags: 0,
            payload_offset: 123_456,
            payload_len: 789_012,
            payload_crc32: 0xDEAD_BEEF,
            reserved: 0,
        };
        let encoded = footer.encode();
        assert_eq!(encoded.len(), SFX_FOOTER_SIZE);
        let decoded = SfxFooter::decode(&encoded).unwrap();
        assert_eq!(decoded, footer);

        let mut bad = encoded;
        bad[0] = b'X';
        assert!(SfxFooter::decode(&bad).is_err());
    }

    #[test]
    fn pack_extract_and_copy_stub_roundtrip() {
        let root = temp_test_dir("roundtrip");
        let stub_path = root.join("stub.exe");
        let app_dir = root.join("app");
        let setup_exe = root.join("Hikaria-Setup.exe");
        let target_dir = root.join("installed");

        let fake_stub = b"MZ_FAKE_PE_STUB_HEADER_BYTES_1234567890";
        fs::write(&stub_path, fake_stub).unwrap();

        fs::create_dir_all(app_dir.join("runtime/bin")).unwrap();
        fs::write(app_dir.join("Hikaria.exe"), b"fake-app-binary").unwrap();
        fs::write(
            app_dir.join("runtime/bin/资源说明.txt"),
            "琉光桌面客户端资源".as_bytes(),
        )
        .unwrap();

        let pack_summary = pack_directory_to_sfx(&stub_path, &app_dir, &setup_exe).unwrap();
        assert_eq!(pack_summary.payload_offset, fake_stub.len() as u64);
        assert_eq!(pack_summary.file_count, 2);

        let footer = read_sfx_footer(&setup_exe).unwrap().unwrap();
        assert_eq!(footer.payload_offset, fake_stub.len() as u64);
        assert_eq!(footer.payload_crc32, pack_summary.payload_crc32);

        let mut last_name = String::new();
        let extract_summary = extract_sfx_payload(&setup_exe, &target_dir, |name, _, _| {
            last_name = name.to_string();
        })
        .unwrap();
        assert_eq!(extract_summary.file_count, 2);
        assert!(!last_name.is_empty());
        assert_eq!(
            fs::read(target_dir.join("Hikaria.exe")).unwrap(),
            b"fake-app-binary"
        );
        assert_eq!(
            fs::read_to_string(target_dir.join("runtime/bin/资源说明.txt")).unwrap(),
            "琉光桌面客户端资源"
        );

        let copied_stub = target_dir.join("Uninstall.exe");
        copy_stub_binary(&setup_exe, extract_summary.payload_offset, &copied_stub).unwrap();
        assert_eq!(fs::read(&copied_stub).unwrap(), fake_stub);
        assert!(read_sfx_footer(&copied_stub).unwrap().is_none());

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn extract_overwrites_readonly_files_and_prunes_stale_managed_files() {
        let root = temp_test_dir("upgrade");
        let stub_path = root.join("stub.exe");
        let app_dir = root.join("app_src");
        let setup_exe = root.join("setup.exe");
        let target_dir = root.join("installed");

        fs::write(&stub_path, b"STUB_BYTES_V2").unwrap();
        fs::create_dir_all(app_dir.join("app")).unwrap();
        fs::create_dir_all(app_dir.join("runtime/bin")).unwrap();
        fs::write(app_dir.join("Hikaria.exe"), b"new-exe-v2").unwrap();
        fs::write(app_dir.join("app/new-0.3.0.jar"), b"jar-v2").unwrap();
        fs::write(app_dir.join("runtime/bin/jvm.dll"), b"jvm-v2").unwrap();

        let pack = pack_directory_to_sfx(&stub_path, &app_dir, &setup_exe).unwrap();

        // 构造旧版本安装目录：含只读文件、旧版残留 JAR、以及顶层非受管文件
        fs::create_dir_all(target_dir.join("app")).unwrap();
        fs::create_dir_all(target_dir.join("runtime/bin")).unwrap();
        let old_exe = target_dir.join("Hikaria.exe");
        fs::write(&old_exe, b"old-exe-v1").unwrap();
        let mut perms = fs::metadata(&old_exe).unwrap().permissions();
        perms.set_readonly(true);
        fs::set_permissions(&old_exe, perms).unwrap();

        let stale_jar = target_dir.join("app/old-0.2.0.jar");
        fs::write(&stale_jar, b"stale-jar").unwrap();
        let stale_runtime = target_dir.join("runtime/bin/obsolete.dll");
        fs::write(&stale_runtime, b"stale-dll").unwrap();
        let user_top_file = target_dir.join("my_notes.txt");
        fs::write(&user_top_file, b"keep-me").unwrap();

        let old_uninstall = target_dir.join("Uninstall.exe");
        fs::write(&old_uninstall, b"OLD_STUB").unwrap();
        let mut uninst_perms = fs::metadata(&old_uninstall).unwrap().permissions();
        uninst_perms.set_readonly(true);
        fs::set_permissions(&old_uninstall, uninst_perms).unwrap();

        let mut verify_calls = 0usize;
        let summary = extract_sfx_payload_with_hooks(
            &setup_exe,
            &target_dir,
            |req| {
                assert!(req > 0);
                Ok(())
            },
            |event| {
                if matches!(event, ExtractProgress::Verifying { .. }) {
                    verify_calls += 1;
                }
            },
        )
        .unwrap();
        assert!(verify_calls > 0);
        assert_eq!(summary.file_count, 3);
        assert_eq!(fs::read(&old_exe).unwrap(), b"new-exe-v2");
        assert!(target_dir.join("app/new-0.3.0.jar").exists());
        assert!(!stale_jar.exists(), "stale app/ JAR should be pruned");
        assert!(
            !stale_runtime.exists(),
            "stale runtime/ file should be pruned"
        );
        assert!(
            user_top_file.exists(),
            "top-level unrelated user file must be preserved"
        );

        copy_stub_binary(&setup_exe, pack.payload_offset, &old_uninstall).unwrap();
        assert_eq!(fs::read(&old_uninstall).unwrap(), b"STUB_BYTES_V2");

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn extract_aborts_before_writing_when_space_check_fails() {
        let root = temp_test_dir("space_fail");
        let stub_path = root.join("stub.exe");
        let app_dir = root.join("app");
        let setup_exe = root.join("setup.exe");
        let target_dir = root.join("out");

        fs::write(&stub_path, b"STUB").unwrap();
        fs::create_dir_all(&app_dir).unwrap();
        fs::write(app_dir.join("Hikaria.exe"), vec![1u8; 4096]).unwrap();
        pack_directory_to_sfx(&stub_path, &app_dir, &setup_exe).unwrap();

        let err = extract_sfx_payload_with_hooks(
            &setup_exe,
            &target_dir,
            |_| Err(io::Error::new(io::ErrorKind::Other, "磁盘空间不足")),
            |_| {},
        )
        .unwrap_err();
        assert!(err.to_string().contains("磁盘空间不足"));
        assert!(!target_dir.exists());

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn pack_and_extract_multithreaded_lzma2_roundtrip() {
        let root = temp_test_dir("lzma2_mt");
        let stub_path = root.join("stub.exe");
        let app_dir = root.join("app");
        let setup_exe = root.join("setup_mt.exe");
        let target_dir = root.join("out");

        fs::write(&stub_path, b"STUB_MT_HEADER").unwrap();
        fs::create_dir_all(app_dir.join("bin")).unwrap();
        // > 1 MiB payload to exercise the multi-threaded Lzma2WriterMt path
        let big_blob: Vec<u8> = (0..(1_200_000usize))
            .map(|i| ((i * 31 + (i >> 8)) & 0xFF) as u8)
            .collect();
        fs::write(app_dir.join("bin/payload.bin"), &big_blob).unwrap();
        fs::write(app_dir.join("Hikaria.exe"), b"exe-bytes").unwrap();

        let pack = pack_directory_to_sfx(&stub_path, &app_dir, &setup_exe).unwrap();
        assert_eq!(pack.file_count, 2);
        let footer = read_sfx_footer(&setup_exe).unwrap().unwrap();
        assert_eq!(footer.version, SFX_VERSION_LZMA2);
        assert_eq!(footer.reserved, 16 << 20);

        let summary = extract_sfx_payload(&setup_exe, &target_dir, |_, _, _| {}).unwrap();
        assert_eq!(summary.file_count, 2);
        assert_eq!(fs::read(target_dir.join("bin/payload.bin")).unwrap(), big_blob);
        assert_eq!(fs::read(target_dir.join("Hikaria.exe")).unwrap(), b"exe-bytes");

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn extract_detects_corrupted_payload_crc() {
        let root = temp_test_dir("corrupt");
        let stub_path = root.join("stub.exe");
        let app_dir = root.join("app");
        let setup_exe = root.join("setup.exe");

        fs::write(&stub_path, b"STUB").unwrap();
        fs::create_dir_all(&app_dir).unwrap();
        fs::write(app_dir.join("a.bin"), vec![42u8; 256]).unwrap();

        let summary = pack_directory_to_sfx(&stub_path, &app_dir, &setup_exe).unwrap();
        let mut bytes = fs::read(&setup_exe).unwrap();
        bytes[summary.payload_offset as usize] ^= 0xFF;
        fs::write(&setup_exe, &bytes).unwrap();

        let err = extract_sfx_payload(&setup_exe, &root.join("out"), |_, _, _| {}).unwrap_err();
        assert!(err.to_string().contains("CRC32"));

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn extract_rejects_zip_slip_traversal() {
        let root = temp_test_dir("zipslip");
        let setup_exe = root.join("evil.exe");

        let mut payload = Vec::new();
        {
            let mut zip = ZipWriter::new(std::io::Cursor::new(&mut payload));
            zip.start_file("../escape.txt", SimpleFileOptions::default())
                .unwrap();
            zip.write_all(b"evil").unwrap();
            zip.finish().unwrap();
        }
        let mut hasher = crc32fast::Hasher::new();
        hasher.update(&payload);
        let footer = SfxFooter {
            magic: SFX_MAGIC,
            version: SFX_VERSION_ZIP,
            flags: 0,
            payload_offset: 4,
            payload_len: payload.len() as u64,
            payload_crc32: hasher.finalize(),
            reserved: 0,
        };
        let mut out = Vec::new();
        out.extend_from_slice(b"STUB");
        out.extend_from_slice(&payload);
        out.extend_from_slice(&footer.encode());
        fs::write(&setup_exe, out).unwrap();

        let err = extract_sfx_payload(&setup_exe, &root.join("out"), |_, _, _| {}).unwrap_err();
        assert!(err.to_string().contains("unsafe zip"));

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn extract_rejects_solid_lzma2_path_traversal() {
        let root = temp_test_dir("lzma2_slip");
        let setup_exe = root.join("evil_v2.exe");

        let mut payload = Vec::new();
        let mut opts = Lzma2Options::with_preset(3);
        opts.lzma_options.dict_size = 256 * 1024;
        let dict_size = opts.lzma_options.dict_size;
        {
            let mut w = Lzma2Writer::new(&mut payload, opts);
            w.write_all(b"HKRSOLID").unwrap();
            w.write_all(&1u32.to_le_bytes()).unwrap();
            w.write_all(&4u64.to_le_bytes()).unwrap();
            let bad_path = b"../escape.txt";
            w.write_all(&(bad_path.len() as u32).to_le_bytes()).unwrap();
            w.write_all(bad_path).unwrap();
            w.write_all(&4u64.to_le_bytes()).unwrap();
            w.write_all(b"evil").unwrap();
            w.finish().unwrap();
        }
        let mut hasher = crc32fast::Hasher::new();
        hasher.update(&payload);
        let footer = SfxFooter {
            magic: SFX_MAGIC,
            version: SFX_VERSION_LZMA2,
            flags: 0,
            payload_offset: 4,
            payload_len: payload.len() as u64,
            payload_crc32: hasher.finalize(),
            reserved: dict_size,
        };
        let mut out = Vec::new();
        out.extend_from_slice(b"STUB");
        out.extend_from_slice(&payload);
        out.extend_from_slice(&footer.encode());
        fs::write(&setup_exe, out).unwrap();

        let err = extract_sfx_payload(&setup_exe, &root.join("out"), |_, _, _| {}).unwrap_err();
        assert!(err.to_string().contains("unsafe archive"));

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn cli_parser_handles_install_uninstall_and_elevation_flags() {
        assert_eq!(
            parse_cli_args(["hikaria-installer.exe"]),
            CliOptions::default()
        );
        assert_eq!(
            parse_cli_args([
                "Uninstall.exe",
                "--uninstall",
                "/S",
                "--remove-data",
                "--dir=C:\\Program Files\\Hikaria"
            ]),
            CliOptions {
                uninstall: true,
                silent: true,
                remove_data: true,
                auto_install: false,
                create_desktop_shortcut: true,
                create_start_menu: true,
                auto_start: None,
                custom_dir: Some(PathBuf::from("C:\\Program Files\\Hikaria")),
            }
        );
        assert_eq!(
            parse_cli_args([
                "setup.exe",
                "--auto-install",
                "--no-desktop",
                "--no-start-menu",
                "--auto-start",
                "--dir",
                "D:\\Apps\\Hikaria"
            ]),
            CliOptions {
                uninstall: false,
                silent: false,
                remove_data: false,
                auto_install: true,
                create_desktop_shortcut: false,
                create_start_menu: false,
                auto_start: Some(true),
                custom_dir: Some(PathBuf::from("D:\\Apps\\Hikaria")),
            }
        );
        assert_eq!(
            parse_cli_args(["setup.exe", "--auto-install", "--no-auto-start"]).auto_start,
            Some(false)
        );
    }

    #[test]
    fn auto_start_registry_helpers_normalize_paths_and_decode_startup_approved() {
        assert_eq!(
            format_run_command(Path::new(r"\\?\C:\Users\demo\AppData\Local\Programs\Hikaria\Hikaria.exe")),
            "\"C:\\Users\\demo\\AppData\\Local\\Programs\\Hikaria\\Hikaria.exe\""
        );
        assert_eq!(
            format_run_command(Path::new(r"C:/Program Files/Hikaria/Hikaria.exe")),
            "\"C:\\Program Files\\Hikaria\\Hikaria.exe\""
        );

        assert_eq!(
            extract_exe_path_from_run_command("\"C:\\Program Files\\Hikaria\\Hikaria.exe\" --minimized"),
            Some("C:\\Program Files\\Hikaria\\Hikaria.exe".to_string())
        );
        assert_eq!(
            extract_exe_path_from_run_command("C:\\Program Files\\Hikaria\\Hikaria.exe"),
            Some("C:\\Program Files\\Hikaria\\Hikaria.exe".to_string())
        );
        assert_eq!(extract_exe_path_from_run_command("   "), None);

        assert!(is_startup_approved_enabled(&[]));
        assert!(is_startup_approved_enabled(&STARTUP_APPROVED_ENABLED_BYTES));
        assert!(is_startup_approved_enabled(&[0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]));
        assert!(!is_startup_approved_enabled(&[0x03, 0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8]));
        assert!(!is_startup_approved_enabled(&[0x07, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]));
    }

    #[test]
    fn install_dir_normalization_and_validation() {
        assert_eq!(
            normalize_picked_install_dir(PathBuf::from("D:\\Apps")),
            PathBuf::from("D:\\Apps\\Hikaria")
        );
        assert_eq!(
            normalize_picked_install_dir(PathBuf::from("D:\\Apps\\Hikaria")),
            PathBuf::from("D:\\Apps\\Hikaria")
        );
        assert_eq!(
            normalize_picked_install_dir(PathBuf::from("D:\\")),
            PathBuf::from("D:\\Hikaria")
        );

        assert!(validate_install_dir(Path::new("")).is_err());
        assert!(validate_install_dir(Path::new("C:\\")).is_err());
        assert!(validate_install_dir(Path::new("D:")).is_err());
        assert!(validate_install_dir(Path::new("D:\\Apps\\Hikaria")).is_ok());
    }

    #[test]
    fn embedded_icon_decodes_to_valid_premultiplied_bgra() {
        let (w, h, bgra) = decode_embedded_icon_premultiplied_bgra().expect("decode hikaria.png");
        assert!(w > 0 && h > 0);
        assert_eq!(bgra.len(), (w as usize) * (h as usize) * 4);
    }

    #[test]
    fn liuli_palettes_have_distinct_modes() {
        let dark = LiuliThemePalette::dark();
        let light = LiuliThemePalette::light();
        assert!(dark.is_dark);
        assert!(!light.is_dark);
        assert!(dark.bg.r < 0.2);
        assert!(light.bg.r > 0.8);
    }
}
