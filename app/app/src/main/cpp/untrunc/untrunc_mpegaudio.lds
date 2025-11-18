/* Linker script to force export avpriv_mpegaudio_decode_header symbol */
{
  global:
    avpriv_mpegaudio_decode_header;
  local:
    *;
};


