(() => {
  const runButton = document.getElementById('run-check');
  const runButtonLabel = document.querySelector('.run-button-label');
  const checkCard = document.getElementById('device-check');
  const summaryKicker = document.getElementById('summary-kicker');
  const summaryTitle = document.getElementById('check-title');
  const summaryDescription = document.getElementById('summary-description');
  const checkBadge = document.getElementById('check-badge');
  const announcement = document.getElementById('scan-announcement');
  const deviceHint = document.getElementById('device-hint');
  const installButton = document.getElementById('install-button');
  const installNote = document.getElementById('install-note');
  const menuToggle = document.getElementById('menu-toggle');
  const mainNav = document.getElementById('main-nav');

  const sensitivePermissions = [
    ['camera', 'camera'],
    ['microphone', 'microphone'],
    ['geolocation', 'location'],
    ['notifications', 'notifications'],
  ];

  const wait = (duration) => new Promise((resolve) => window.setTimeout(resolve, duration));

  function setCheck(name, state, status, detail) {
    const row = document.querySelector(`[data-check="${name}"]`);
    if (!row) return;
    row.dataset.status = state;
    row.querySelector('.row-status').textContent = status;
    if (detail) row.querySelector('.row-detail').textContent = detail;
  }

  function getEnvironment() {
    const ua = navigator.userAgent || '';
    const touchMac = navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1;
    let platform = 'other';
    let platformName = 'another device';

    if (/iphone|ipad|ipod/i.test(ua) || touchMac) {
      platform = 'ios';
      platformName = 'iPhone or iPad';
    } else if (/android/i.test(ua)) {
      platform = 'android';
      platformName = 'Android';
    } else if (/windows/i.test(ua)) {
      platform = 'windows';
      platformName = 'Windows';
    } else if (/macintosh|mac os x/i.test(ua)) {
      platform = 'macos';
      platformName = 'macOS';
    } else if (/cros/i.test(ua)) {
      platform = 'other';
      platformName = 'ChromeOS';
    } else if (/linux/i.test(ua)) {
      platform = 'linux';
      platformName = 'Linux';
    }

    let browserName = 'a browser';
    if (/edg\//i.test(ua)) browserName = 'Microsoft Edge';
    else if (/samsungbrowser/i.test(ua)) browserName = 'Samsung Internet';
    else if (/opr\//i.test(ua)) browserName = 'Opera';
    else if (/firefox|fxios/i.test(ua)) browserName = 'Firefox';
    else if (/crios|chrome/i.test(ua)) browserName = 'Chrome';
    else if (/safari/i.test(ua) && !/chrome|crios/i.test(ua)) browserName = 'Safari';

    // Chromium's reduced user-agent data can give a better platform hint when available.
    const clientPlatform = navigator.userAgentData && navigator.userAgentData.platform;
    if (clientPlatform && platform === 'other') {
      const clientLower = clientPlatform.toLowerCase();
      if (clientLower.includes('windows')) { platform = 'windows'; platformName = 'Windows'; }
      else if (clientLower.includes('mac')) { platform = 'macos'; platformName = 'macOS'; }
      else if (clientLower.includes('android')) { platform = 'android'; platformName = 'Android'; }
      else if (clientLower.includes('linux')) { platform = 'linux'; platformName = 'Linux'; }
      else if (clientLower.includes('ios')) { platform = 'ios'; platformName = 'iPhone or iPad'; }
    }

    return { platform, platformName, browserName };
  }

  async function readThisSitePermissions() {
    if (!navigator.permissions || typeof navigator.permissions.query !== 'function') return null;

    const records = await Promise.all(sensitivePermissions.map(async ([permission, label]) => {
      try {
        const result = await navigator.permissions.query({ name: permission });
        return { label, state: result.state };
      } catch (_error) {
        return { label, state: 'unsupported' };
      }
    }));

    const supported = records.filter((record) => record.state !== 'unsupported');
    if (supported.length === 0) return null;
    return { granted: supported.filter((record) => record.state === 'granted').map((record) => record.label) };
  }

  function highlightRecommendedTool(platform, platformName) {
    const cards = document.querySelectorAll('.tool-card');
    cards.forEach((card) => {
      const isSuggested = card.dataset.platform === platform;
      card.classList.toggle('is-suggested', isSuggested);
      const badge = card.querySelector('.platform-fit');
      if (badge) badge.hidden = !isSuggested;
    });

    if (platform === 'other') {
      deviceHint.hidden = true;
      return;
    }
    deviceHint.textContent = `We detected ${platformName} from a browser hint and highlighted a matching option. This can be inaccurate—choose your actual device if needed.`;
    deviceHint.hidden = false;
  }

  async function runQuickCheck() {
    if (runButton.disabled) return;
    runButton.disabled = true;
    runButton.setAttribute('aria-busy', 'true');
    runButton.classList.add('is-loading');
    runButtonLabel.textContent = 'Checking browser signals…';
    checkCard.dataset.state = 'checking';
    checkBadge.textContent = 'CHECKING';
    summaryKicker.textContent = 'LOCAL CHECK IN PROGRESS';
    summaryTitle.textContent = 'Checking browser-only signals.';
    summaryDescription.textContent = 'No files, apps, or private device data are being opened.';
    announcement.textContent = 'Quick browser check in progress.';

    ['connection', 'permissions', 'environment'].forEach((name) => setCheck(name, 'checking', 'Checking…'));
    setCheck('malware', 'info', 'Not available', 'A website cannot access your files or installed apps.');

    let secure = false;
    let permissions = null;
    let environment = null;

    try {
      environment = getEnvironment();
      secure = Boolean(window.isSecureContext);
      await wait(220);
      setCheck(
        'connection',
        secure ? 'pass' : 'attention',
        secure ? 'Secure' : 'Needs HTTPS',
        secure
          ? 'This page is in a secure browser context.'
          : 'This page is not in a secure browser context. Avoid entering sensitive information here.',
      );

      permissions = await readThisSitePermissions();
      await wait(180);
      if (!permissions) {
        setCheck('permissions', 'info', 'Not exposed', 'This browser does not expose these permission states to the page.');
      } else if (permissions.granted.length > 0) {
        setCheck(
          'permissions',
          'attention',
          `${permissions.granted.length} to review`,
          `Granted to this site: ${permissions.granted.join(', ')}. Revoke any access you do not expect.`,
        );
      } else {
        setCheck('permissions', 'pass', 'No access', 'No queried sensitive permissions are currently granted to this site.');
      }

      await wait(180);
      setCheck(
        'environment',
        'info',
        'Detected',
        `${environment.platformName} · ${environment.browserName}. This best-effort hint stays on this device.`,
      );
      setCheck('malware', 'info', 'Not available', 'Websites cannot inspect your files, installed apps, or antivirus engine.');
      highlightRecommendedTool(environment.platform, environment.platformName);

      const hasGrantedPermissions = Boolean(permissions && permissions.granted.length > 0);
      const needsAttention = !secure || hasGrantedPermissions;
      checkCard.dataset.state = needsAttention ? 'caution' : 'done';
      checkBadge.textContent = needsAttention ? 'REVIEW' : 'LIMITED CHECK';
      summaryKicker.textContent = needsAttention ? 'A BROWSER SETTING MAY NEED REVIEW' : 'BROWSER SIGNALS CHECKED';

      if (!secure) {
        summaryTitle.textContent = 'This page needs a secure connection.';
        summaryDescription.textContent = 'Use the site over HTTPS before trusting it with sensitive information. This still is not a malware scan.';
      } else if (hasGrantedPermissions) {
        summaryTitle.textContent = 'Review this site’s permissions.';
        summaryDescription.textContent = 'Some access is granted to this website. That is not proof of malware—revoke anything you do not recognize.';
      } else {
        summaryTitle.textContent = 'Browser checks are complete.';
        summaryDescription.textContent = 'No issue was found in the browser signals checked. This cannot tell whether your device has malware.';
      }
      announcement.textContent = 'Browser checks complete. This is not a whole-device malware scan.';
    } catch (_error) {
      checkCard.dataset.state = 'caution';
      checkBadge.textContent = 'PARTIAL';
      summaryKicker.textContent = 'CHECK COULD NOT FINISH';
      summaryTitle.textContent = 'Some browser details are unavailable.';
      summaryDescription.textContent = 'Use your device’s built-in security app for a full malware scan.';
      announcement.textContent = 'The browser check was incomplete. No files were accessed.';
      setCheck('connection', 'info', 'Not checked', 'The page could not complete this browser check.');
      setCheck('permissions', 'info', 'Not checked', 'Permission information was not available.');
      setCheck('environment', 'info', 'Unavailable', 'Use your device settings to confirm the operating system.');
      setCheck('malware', 'info', 'Not available', 'Use an official device security tool for a full malware scan.');
    } finally {
      runButton.disabled = false;
      runButton.removeAttribute('aria-busy');
      runButton.classList.remove('is-loading');
      runButtonLabel.textContent = 'Run the check again';
    }
  }

  runButton.addEventListener('click', runQuickCheck);

  if (menuToggle && mainNav) {
    menuToggle.addEventListener('click', () => {
      const isOpen = menuToggle.getAttribute('aria-expanded') === 'true';
      menuToggle.setAttribute('aria-expanded', String(!isOpen));
      menuToggle.setAttribute('aria-label', isOpen ? 'Open navigation' : 'Close navigation');
      mainNav.classList.toggle('is-open', !isOpen);
    });
    mainNav.querySelectorAll('a').forEach((link) => {
      link.addEventListener('click', () => {
        menuToggle.setAttribute('aria-expanded', 'false');
        menuToggle.setAttribute('aria-label', 'Open navigation');
        mainNav.classList.remove('is-open');
      });
    });
  }

  let installPrompt = null;
  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    installPrompt = event;
    installButton.hidden = false;
  });

  installButton.addEventListener('click', async () => {
    if (!installPrompt) return;
    installButton.disabled = true;
    try {
      await installPrompt.prompt();
      await installPrompt.userChoice;
    } catch (_error) {
      // Installation is optional; the site remains usable in the browser.
    } finally {
      installPrompt = null;
      installButton.hidden = true;
      installButton.disabled = false;
    }
  });

  const isAppleMobile = /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const isStandalone = (window.matchMedia && window.matchMedia('(display-mode: standalone)').matches) || navigator.standalone === true;
  if (isAppleMobile && !isStandalone) installNote.hidden = false;

  if ('serviceWorker' in navigator) {
    const localHost = ['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname);
    if (window.location.protocol === 'https:' || localHost) {
      window.addEventListener('load', () => {
        navigator.serviceWorker.register('./sw.js').catch(() => {
          // The page remains fully usable if offline installation is unavailable.
        });
      });
    }
  }
})();
