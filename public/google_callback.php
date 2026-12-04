<?php
session_start();

require_once __DIR__ . '/../config/db.php';
require_once __DIR__ . '/../config/google.php';
require_once __DIR__ . '/../classes/User.php';

function failGoogleLogin($message) {
    $_SESSION['oauth_error'] = $message;
    header("Location: login.php");
    exit;
}

// 1. Handle cancellation or Google error
if (isset($_GET['error'])) {
    failGoogleLogin("Google sign-in was cancelled or denied.");
}

// 2. Verify OAuth state token (CSRF protection)
$returnedState = $_GET['state'] ?? '';
$expectedState = $_SESSION['google_oauth_state'] ?? '';
unset($_SESSION['google_oauth_state']);

if (empty($returnedState) || empty($expectedState) || !hash_equals($expectedState, $returnedState)) {
    failGoogleLogin("Invalid Google login session. Please try again.");
}

// 3. Ensure authorization code is present
$code = $_GET['code'] ?? '';
if (empty($code)) {
    failGoogleLogin("Missing authorization code from Google.");
}

// 4. Exchange authorization code for access token
$ch = curl_init('https://oauth2.googleapis.com/token');
curl_setopt_array($ch, [
    CURLOPT_POST           => true,
    CURLOPT_POSTFIELDS     => http_build_query([
        'code'          => $code,
        'client_id'     => GOOGLE_CLIENT_ID,
        'client_secret' => GOOGLE_CLIENT_SECRET,
        'redirect_uri'  => GOOGLE_REDIRECT_URI,
        'grant_type'    => 'authorization_code'
    ]),
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_TIMEOUT        => 15
]);
$tokenResponse = curl_exec($ch);
$curlError = curl_error($ch);
$httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
curl_close($ch);

if ($tokenResponse === false || $httpCode !== 200) {
    failGoogleLogin("Could not authenticate with Google. " . ($curlError ?: "Please check your Client ID/Secret and redirect URI."));
}

$tokenData = json_decode($tokenResponse, true);
$accessToken = $tokenData['access_token'] ?? '';
if (empty($accessToken)) {
    failGoogleLogin("Google did not return an access token.");
}

// 5. Fetch user profile from Google OpenID Connect userinfo endpoint
$ch = curl_init('https://openidconnect.googleapis.com/v1/userinfo');
curl_setopt_array($ch, [
    CURLOPT_HTTPHEADER     => ['Authorization: Bearer ' . $accessToken],
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_TIMEOUT        => 15
]);
$userResponse = curl_exec($ch);
$userHttpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
curl_close($ch);

if ($userResponse === false || $userHttpCode !== 200) {
    failGoogleLogin("Failed to fetch your Google profile information.");
}

$googleUser = json_decode($userResponse, true);
$googleId = $googleUser['sub'] ?? '';
$email    = $googleUser['email'] ?? '';
$name     = $googleUser['name'] ?? '';

if (empty($googleUser['email_verified'])) {
    failGoogleLogin("Please use a Google account with a verified email address.");
}

// 6. Log in or register user in CodeSnip Vault
$userModel = new User($pdo);
$result = $userModel->loginOrRegisterWithGoogle($googleId, $email, $name);

if (!is_array($result)) {
    failGoogleLogin($result);
}

session_regenerate_id(true);
$_SESSION['user_id']   = $result['id'];
$_SESSION['username']  = $result['username'];
$_SESSION['role']      = $result['role'];
$_SESSION['dark_mode'] = $result['dark_mode'];

header("Location: dashboard.php");
exit;
