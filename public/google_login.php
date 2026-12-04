<?php
session_start();

if (isset($_SESSION['user_id'])) {
    header("Location: dashboard.php");
    exit;
}

require_once __DIR__ . '/../config/google.php';

if (
    GOOGLE_CLIENT_ID === 'PASTE_YOUR_CLIENT_ID_HERE' ||
    GOOGLE_CLIENT_SECRET === 'PASTE_YOUR_CLIENT_SECRET_HERE' ||
    empty(GOOGLE_CLIENT_ID) ||
    empty(GOOGLE_CLIENT_SECRET)
) {
    $_SESSION['oauth_error'] = "Google Login is not configured yet. Please add your Client ID and Secret in config/google.php.";
    header("Location: login.php");
    exit;
}

// Generate CSRF state token for OAuth flow
$state = bin2hex(random_bytes(16));
$_SESSION['google_oauth_state'] = $state;

$params = [
    'client_id'     => GOOGLE_CLIENT_ID,
    'redirect_uri'  => GOOGLE_REDIRECT_URI,
    'response_type' => 'code',
    'scope'         => 'openid email profile',
    'state'         => $state,
    'access_type'   => 'online',
    'prompt'        => 'select_account'
];

$authUrl = 'https://accounts.google.com/o/oauth2/v2/auth?' . http_build_query($params);
header("Location: " . $authUrl);
exit;
