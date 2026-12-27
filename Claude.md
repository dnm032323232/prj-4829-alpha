# AI Companion Mod — Eksiksiz Geliştirme Anayasası (CLAUDE.md)

## 1. Çalışma Protokolü ve Disiplin
- **Önce Planla, Sonra Kodla:** Kullanıcı açıkça "kodla" veya "yaz" demeden tek satır kod üretme. Önce yapılacak değişikliğin 5 maddelik kısa mimari planını sun ve kullanıcı onayı al.
- **Adım Adım İlerleme:** Tek seferde en fazla 2 dosya oluştur veya güncelle. Tüm sistemi tek seferde yazmaya kalkışma; `TASKS.md` dosyasındaki sıradaki tek görevi bitir.
- **Hafıza Güncellemesi:** Tamamlanan her görevden sonra `ARCHITECTURE.md` (yeni eklenen sınıfların 1 satırlık özeti) ve `TASKS.md` (`[x]` işareti) dosyalarını mutlaka güncelle.
- **Doğrulama Zorunluluğu:** Kod değişikliği içeren her yanıtın sonunda kullanıcıya çalıştırması için tek satırlık derleme/test komutu (`gradlew.bat build`) ver.

## 2. Mimari ve Dosya Boyutu Kuralları (Spagetti Kod Yasağı)
- **250 Satır Sınırı:** Hiçbir Java sınıfı 250 satırı geçemez.
- **Numaralı Dosya Yasağı:** Bir sınıf büyüdüğünde `Combat2.java`, `Helper2.java` gibi numaralı kopyalar oluşturmak KESİNLİKLE YASAKTIR. Bunun yerine sorumluluklara göre alt klasör (`combat/`, `navigation/`, `brain/`) aç ve her alt yeteneği kendi açıklayıcı adıyla (`TargetSelector.java`, `ShieldBlockHandler.java`) ayrı dosyaya böl.
- **Orkestra Şefi (Pipeline) Yapısı:** Ana sınıf (`CompanionPlayer.java`) 150 satırı geçemez; içinde iş mantığı barındırmaz, sadece `CompanionModule` arayüzünü uygulayan modülleri sırayla çalıştırır.
- **Ortak Durum (Blackboard):** Modüller doğrudan birbirini çağırmaz; çakışmaları önlemek için ortak bir `CompanionBlackboard` nesnesi üzerinden haberleşir (örneğin `busyWithCombat = true` ise takip modülü otomatik durur).
- **Client / Server Ayrımı:** Render, ekran ve GUI sınıfları (`client/`) ile fizik, yapay zeka ve dünya mantığı (`server/` veya ortak çekirdek) kesin çizgilerle ayrılır.

## 3. Minecraft Kaynak Kodu ve Sürüm Kuralları
- **Sıfır Tahmin (Mojang Mappings):** Sadece kullanıcının sağladığı Minecraft kaynak kodlarındaki (`net.minecraft.*`) gerçek sınıf, alan ve metot imzalarını kullan. Emin olmadığın bir metodu tahmin etme; önce kullanıcıdan ilgili Minecraft kaynak dosyasını iste.
- **Sürüm Yükseltme Disiplini:** Üst sürümlere (`1.21.x -> 26.x`) geçerken çalışan mimariyi baştan yazma; yalnızca kırılan Minecraft API imzalarını hedef sürümün kaynak kodlarına göre uyarla.

## 4. Network ve Paket Güvenliği (Zero-Crash Garantisi)
- **Spawn Sıralaması:** Oyuncu gövdesi (`ServerPlayer` alt sınıfı) dünyaya eklenirken önce mutlaka `ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(...)` gönderilir, ardından `addEntity` paketi gönderilir.
- **Boş Paket Yasağı:** `ClientboundSetEquipmentPacket` veya metadata paketleri oluşturulurken liste boşsa (`isEmpty()`) ASLA paket gönderilmez.
- **Benzersiz Kimlik:** Companion UUID'si daima sunucudaki gerçek oyunculardan bağımsız üretilir; aynı isimle çağrılsa bile oturum UUID'si çakışmaz.
- **Senkronizasyon:** `setPos()` sonrası entity çarpışma kutusu (`reapplyPosition()`) mutlaka güncellenir.

## 5. Fizik, Hareket ve Savaş Standartları
- **Bakış Açısı (Pitch/Yaw):** Minecraft koordinat sisteminde aşağı bakmak pozitif (`+pitch`), yukarı bakmak negatif (`-pitch`) açıdır: `pitch = -Math.toDegrees(Math.atan2(dy, horizontalDist))`. Kafa hareketi yumuşatılır ve `±45°` ile sınırlandırılır.
- **Kişisel Alan (İç İçe Geçme Yasağı):** Takip sırasında hedefe `1.8` bloktan fazla yaklaşılmaz; yalnızca `4.0` bloktan uzaktayken sprint açılır.
- **Duvar Kayması:** Yatay çarpışma (`horizontalCollision`) anında fizik adımı tamamen durdurulmaz; vanilla `travel()` pipeline'ının duvar boyunca kaymasına izin verilir.
- **Hasar ve Modlar:** `PASSIVE` modda hasar alınmaz; `NEUTRAL` ve `AGGRESSIVE` modlarda zırh, kalkan bloklama ve Totem of Undying mekanikleri gerçek oyuncu gibi çalışır.

## 6. Test ve Hata Ayıklama Kuralları
- **Otomatik GameTest:** Eklenen her yeni modül veya mekanik için ilgili `...GameTest.java` dosyasına o davranışı doğrulayan otomatik test eklenir.
- **Hata Çözüm Disiplini:** Bir test veya oyun içi özellik başarısız olduğunda tahmin yürütme; logdaki/testteki kök nedeni tek cümleyle açıkla ve sadece ilgili tek dosyada en küçük düzeltmeyi yap.
- **Tek Satır Komut:** Kullanıcıya verilen tüm Windows CMD / PowerShell komutları tek satırda, doğrudan kopyala-yapıştır çalıştırılabilir formatta sunulur.

## 7. Sürüm Geçmişi ve Değişiklik Günlüğü (CHANGELOG.md)
- **Zorunlu Kayıt:** Tamamlanan her görev veya sürüm yükseltmesinden sonra proje kök dizinindeki `CHANGELOG.md` dosyasının en üstüne yeni kayıt ekle.
- **Sürüm Formatı:** Kayıtları `v<ModSürümü> (MC <MinecraftSürümü>) - <Tarih>` başlığı altında tut (örneğin: `## v0.1.0 (MC 1.21.1)`).
- **Kategori Ayrımı:** Her sürüm notunu mutlaka şu 3 başlık altında özetle:
  - **Eklenenler (Added):** Yeni modüller, komutlar ve yetenekler (nasıl kullanıldığıyla birlikte).
  - **Düzeltilenler (Fixed):** Giderilen fizik, paket veya yapay zeka hataları.
  - **Sürüm Uyumluluğu (Porting/API):** Minecraft sürüm geçişlerinde değişen sınıflar ve teknik notlar.

## 8. Multiloader
- **Multi-Loader İzolasyonu (`common/`):** Tüm oyun mantığı, yapay zeka, fizik ve komutlar `common/` modülüne yazılır. `common/` içinde `net.fabricmc.*` veya `net.neoforged.*` importu kullanmak KESİNLİKLE YASAKTIR; loader'a özel işlemler küçük bir `PlatformHelper` arayüzü üzerinden `fabric/` ve `neoforge/` modüllerine bağlanır.


## 9. ## CI Failure & Log Recovery Protocol (Mandatory)
1. **Never Guess API Signatures:** Do not guess Minecraft/Mojang 1.21.1 mappings or imports when a build fails. Always read the exact `error:` lines first.
2. **TLS/EOF Log Download Fallback:** If downloading raw GitHub Actions `.zip` logs fails with a TLS/EOF or network error:
   - Wait for a short cooldown (`sleep 10` to `15` seconds) and retry once.
   - Immediately fall back to querying the GitHub **Check Runs & Annotations API** (`GET /repos/{owner}/{repo}/commits/{sha}/check-runs` and `GET /repos/{owner}/{repo}/check-runs/{check_run_id}/annotations`), which returns JSON compiler errors directly from `https://github.com` without hitting raw log blob servers.
3. **Self-Healing CI Output (`.github/workflows/build.yml`):** Ensure the build workflow captures compiler `error:` lines on failure and writes them into `$GITHUB_STEP_SUMMARY` so error diagnostics are always readable via API without raw log downloads.
4. **User Escalation Only as Last Resort:** Only ask the user for local `gradlew.bat build` error lines or source files if both the cooldown retry and Check Runs/Annotations API fail to return the compiler output.
