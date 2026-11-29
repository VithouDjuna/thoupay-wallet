ui=true

api_addr     = "http://vault:8200"
cluster_addr = "http://vault:8201"
disable_mlock = true

# --- Listener configuration ---
listener "tcp" {
  address         = "[::]:8200"
  tls_disable        = "true"
}


# --- Integrated storage ---
storage "raft" {
  path    = "/vault/file"
}