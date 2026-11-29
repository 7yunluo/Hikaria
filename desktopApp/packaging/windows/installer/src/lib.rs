pub mod config;
pub mod sfx;

#[cfg(windows)]
pub mod ui;
#[cfg(windows)]
pub mod win_ops;

#[cfg(test)]
mod tests {
    use crate::config::{parse_cli_args, CliOptions, LiuliThemePalette};
    use crate::sfx::{
        copy_stub_binary, decode_embedded_icon_premultiplied_bgra, extract_sfx_payload,
        pack_directory_to_sfx, read_sfx_footer, SfxFooter, SFX_FOOTER_SIZE, SFX_MAGIC, SFX_VERSION,
    };
    use std::fs;
    use std::io::Write;
    use std::path::PathBuf;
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
            version: SFX_VERSION,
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
    fn cli_parser_handles_install_uninstall_and_dir_flags() {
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
                custom_dir: Some(PathBuf::from("C:\\Program Files\\Hikaria")),
            }
        );
        assert_eq!(
            parse_cli_args(["setup.exe", "--silent", "--dir", "D:\\Apps\\Hikaria"]),
            CliOptions {
                uninstall: false,
                silent: true,
                remove_data: false,
                custom_dir: Some(PathBuf::from("D:\\Apps\\Hikaria")),
            }
        );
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
