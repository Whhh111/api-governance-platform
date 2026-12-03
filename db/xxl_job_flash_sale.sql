USE xxl_job;
SET NAMES utf8mb4;
SET time_zone = '+08:00';

INSERT INTO xxl_job_group (app_name, title, address_type, update_time)
SELECT 'mall-flash-sale', '商城抢购', 0, NOW()
WHERE NOT EXISTS (SELECT 1 FROM xxl_job_group WHERE app_name = 'mall-flash-sale');

SET @next_open = TIMESTAMP(
  CURDATE() + INTERVAL IF(CURTIME() >= MAKETIME(19, 0, 0), 1, 0) DAY,
  MAKETIME(19, 0, 0)
);

INSERT INTO xxl_job_info (
  job_group, job_desc, add_time, update_time, author, schedule_type, schedule_conf, misfire_strategy,
  executor_route_strategy, executor_handler, executor_block_strategy, executor_timeout,
  executor_fail_retry_count, glue_type, glue_updatetime, trigger_status, trigger_next_time
)
SELECT g.id, '每日 19:00 开启商城抢购', NOW(), NOW(), 'mall', 'CRON', '0 0 19 * * ?',
       'FIRE_ONCE_NOW', 'FIRST', 'openMallFlashSale', 'SERIAL_EXECUTION', 30, 3,
       'BEAN', NOW(), 1, UNIX_TIMESTAMP(@next_open) * 1000
FROM xxl_job_group g
WHERE g.app_name = 'mall-flash-sale'
  AND NOT EXISTS (
    SELECT 1 FROM xxl_job_info j WHERE j.job_group = g.id AND j.executor_handler = 'openMallFlashSale'
  );
