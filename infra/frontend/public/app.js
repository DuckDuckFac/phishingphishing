// Fetch version info and update the page
async function loadVersionInfo() {
    try {
        const response = await fetch('version-info.json');
        const data = await response.json();

        // Update version badge
        const versionBadge = document.getElementById('app-version');
        versionBadge.textContent = `v${data.versionName} (${data.versionCode})`;

        // Update build date
        const buildDate = document.getElementById('build-date');
        if (data.buildDate) {
            const date = new Date(data.buildDate);
            buildDate.textContent = `빌드: ${date.toLocaleDateString('ko-KR')} ${date.toLocaleTimeString('ko-KR')}`;
        }

        // Update commit SHA
        const commitSha = document.getElementById('commit-sha');
        if (data.commitSha) {
            commitSha.textContent = data.commitSha.substring(0, 8);
        }

        // Update download link with versioned filename
        const downloadBtn = document.getElementById('download-btn');
        const apkFilename = `PhishingPhishing-v${data.versionName}-${data.versionCode}.apk`;
        downloadBtn.href = apkFilename;
        // Set download attribute to specify the filename when downloaded
        downloadBtn.download = apkFilename;

        // Update QR code URL to use versioned filename
        generateQRCode(apkFilename);

        // Update changelog
        const changelogDiv = document.getElementById('changelog');
        if (data.changelog && data.changelog.length > 0) {
            changelogDiv.innerHTML = data.changelog.map(item => {
                const typeClass = item.type || 'feature';
                const typeText = {
                    'feature': '새 기능',
                    'fix': '버그 수정',
                    'improvement': '개선',
                    'chore': '기타'
                }[typeClass] || '변경';

                return `
                    <div class="changelog-item">
                        <span class="changelog-item-type ${typeClass}">${typeText}</span>
                        ${item.message}
                    </div>
                `;
            }).join('');
        } else {
            changelogDiv.innerHTML = '<p>변경사항이 없습니다.</p>';
        }
    } catch (error) {
        console.error('Failed to load version info:', error);

        // Set default values on error
        document.getElementById('app-version').textContent = 'v1.0';
        document.getElementById('build-date').textContent = '';
        document.getElementById('commit-sha').textContent = 'unknown';
        document.getElementById('changelog').innerHTML = '<p>변경사항 정보를 불러올 수 없습니다.</p>';

        // Still generate QR code with fallback
        generateQRCode('app.apk');
    }
}

// Generate QR code for APK download
function generateQRCode(apkFilename = 'app.apk') {
    const qrCodeElement = document.getElementById('qrcode');
    qrCodeElement.innerHTML = ''; // Clear any existing QR code

    const apkUrl = window.location.origin + '/' + apkFilename;

    new QRCode(qrCodeElement, {
        text: apkUrl,
        width: 200,
        height: 200,
        colorDark: '#2563eb',
        colorLight: '#ffffff',
        correctLevel: QRCode.CorrectLevel.H
    });
}

// Track download
document.getElementById('download-btn')?.addEventListener('click', function(e) {
    const filename = e.target.href.split('/').pop();
    console.log('APK download started:', filename);

    // You can add analytics tracking here if needed
    if (typeof gtag !== 'undefined') {
        gtag('event', 'download', {
            'event_category': 'APK',
            'event_label': filename
        });
    }
});

// Initialize when DOM is loaded
if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', loadVersionInfo);
} else {
    loadVersionInfo();
}
