<?php
session_start();
header('Content-Type: application/json');

// Ensure user is logged in
if (!isset($_SESSION['user_id'])) {
    http_response_code(401);
    echo json_encode([
        'success' => false,
        'message' => 'Unauthorized. Please log in.'
    ]);
    exit;
}

require_once __DIR__ . '/../config/db.php';
require_once __DIR__ . '/../classes/Snippet.php';

$userId = $_SESSION['user_id'];
$snippetModel = new Snippet($pdo);

// Read GET parameters
$search   = trim($_GET['search'] ?? '');
$language = trim($_GET['language'] ?? '');
$tag      = trim($_GET['tag'] ?? '');
$page     = isset($_GET['page']) ? max(1, (int)$_GET['page']) : 1;
$limit    = isset($_GET['limit']) ? max(1, min(50, (int)$_GET['limit'])) : 10;

try {
    $data = $snippetModel->getUserSnippets($userId, $page, $limit, $search, $language, $tag);

    echo json_encode([
        'success'    => true,
        'total'      => $data['total'],
        'page'       => $data['page'],
        'totalPages' => $data['totalPages'],
        'snippets'   => $data['snippets']
    ], JSON_PRETTY_PRINT);
} catch (Exception $e) {
    http_response_code(500);
    echo json_encode([
        'success' => false,
        'message' => 'Database error: ' . $e->getMessage()
    ]);
}
