import { useRef, useState, type DragEvent } from 'react';
import { InboxOutlined } from '@ant-design/icons';
import { Typography, Space, message } from 'antd';

const { Text, Title } = Typography;

interface PackageDropzoneProps {
  onFileSelected: (file: File) => void;
  disabled?: boolean;
}

/**
 * 大面积拖拽上传区。
 * 保持 demo 的视觉风格：渐变背景、大圆角、清晰的文案引导。
 */
export default function PackageDropzone({
  onFileSelected,
  disabled = false,
}: PackageDropzoneProps) {
  const [isDragging, setIsDragging] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const handleDragOver = (e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    if (!disabled) setIsDragging(true);
  };

  const handleDragLeave = () => setIsDragging(false);

  const handleDrop = (e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    setIsDragging(false);
    if (disabled) return;

    const file = e.dataTransfer.files[0];
    if (file && file.name.endsWith('.zip')) {
      onFileSelected(file);
      return;
    }

    if (file) {
      message.warning('仅支持上传 .zip 格式的游戏包');
    }
  };

  const handleClick = () => {
    if (!disabled) inputRef.current?.click();
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file?.name.endsWith('.zip')) {
      onFileSelected(file);
    } else if (file) {
      message.warning('仅支持上传 .zip 格式的游戏包');
    }
    // Reset so same file can be re-selected
    e.target.value = '';
  };

  return (
    <div
      className={`package-dropzone ${isDragging ? 'package-dropzone--active' : ''}`}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      onClick={handleClick}
      style={{
        padding: '48px 24px',
        textAlign: 'center',
        cursor: disabled ? 'not-allowed' : 'pointer',
        opacity: disabled ? 0.5 : 1,
      }}
    >
      <input
        ref={inputRef}
        type="file"
        accept=".zip"
        style={{ display: 'none' }}
        onChange={handleFileChange}
      />
      <Space direction="vertical" size="middle">
        <InboxOutlined
          style={{ fontSize: 56, color: '#1677ff' }}
        />
        <div>
          <Title level={4} style={{ margin: 0 }}>
            拖拽 zip 包到这里，或点击选择文件
          </Title>
          <Text type="secondary">
            系统会自动解析 manifest.json、校验入口文件与资源清单
          </Text>
        </div>
        <div>
          <Text type="secondary" style={{ fontSize: 12 }}>
            仅支持 .zip 格式 · 最大 200MB · 上传前不会立即发布
          </Text>
        </div>
      </Space>
    </div>
  );
}
