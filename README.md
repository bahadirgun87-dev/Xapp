# X TV – Mi Box için x.com uygulaması

x.com'u Android TV üzerinde, kumanda ile gezilebilir şekilde açar. Videolar ve canlı yayınlar tam ekran oynar.

## APK üretme (iki yol)

**A) Android Studio:** Klasörü aç → Build > Build APK(s) → `app/build/outputs/apk/debug/app-debug.apk`

**B) GitHub Actions (bilgisayara kurulum gerekmez):** Klasörü yeni bir GitHub deposuna yükle →
Actions > "APK derle" > Run workflow → bitince "xtv-debug-apk" çıktısını indir.

## Mi Box'a kurma
1. Mi Box: Ayarlar > Cihaz Tercihleri > Hakkında > "Derleme"ye 7 kez bas (geliştirici modu)
2. Ayarlar > Cihaz Tercihleri > Geliştirici seçenekleri > USB/ağ hata ayıklama: Açık
3. Bilgisayardan: `adb connect <MiBox-IP>:5555` ardından `adb install app-debug.apk`
   (Alternatif: APK'yı "Send Files to TV" uygulamasıyla gönder.)

## Kumanda
| Tuş | İşlev |
|---|---|
| Yön tuşları | İmleci hareket ettir (basılı tutunca hızlanır; ekran kenarında kaydırır) |
| OK | Tıkla |
| Menü / Ayarlar | Ana sayfa, Keşfet, Adrese git, yakınlaştırma, yenile, çıkış |
| Geri | Tam ekrandan çık → sayfada geri → (2 sn içinde ikinci basış) çık |
| Tam ekran videoda OK / ◀ ▶ | Oynat-duraklat / ±10 sn |
| Medya tuşları | Oynat-duraklat, ileri/geri sar |
| CH +/- veya Page Up/Down | Hızlı kaydırma |

İlk açılışta x.com girişini kendiniz yaparsınız; oturum çerezlerde kalıcıdır.
