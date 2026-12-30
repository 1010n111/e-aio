UPDATE eaio_platform.param
SET param_value = 'jpg,jpeg,png,gif,webp,bmp,pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,jsonl,zip,7z',
    updated_at = now()
WHERE param_key = 'platform.file.allowed-ext'
  AND param_value NOT LIKE '%jsonl%';
